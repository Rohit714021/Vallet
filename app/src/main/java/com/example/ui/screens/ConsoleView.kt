package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InvestmentAssetEntity
import com.example.data.local.InvestmentSectorType
import com.example.data.local.LoanAccountEntity
import com.example.data.local.TransactionNature
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.domain.AssetAnalytics
import com.example.domain.ConsolePortfolioSummary
import com.example.domain.InsuranceAnalytics
import com.example.domain.LoanAnalytics
import com.example.domain.NetWorthSummary
import com.example.ui.components.TrackerCard
import com.example.ui.theme.ChartSlicePalette
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.CyanMist
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.InvestmentYellow
import com.example.ui.theme.LoanBlue
import com.example.ui.theme.WarmAmber
import com.example.ui.viewmodel.TrackerViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class ConsoleSectionTab(val label: String) {
  INVESTMENTS("Investments"),
  LOANS("Loans / Debts"),
  INSURANCE("Insurance"),
}

@Stable
class ConsoleOverlayState {
  var selectedTab by mutableStateOf(ConsoleSectionTab.INVESTMENTS)
  var editingAsset by mutableStateOf<InvestmentAssetEntity?>(null)
  var addingAsset by mutableStateOf(false)
  var valuateAsset by mutableStateOf<InvestmentAssetEntity?>(null)
  var editingLoan by mutableStateOf<LoanAccountEntity?>(null)
  var addingLoan by mutableStateOf(false)
  var editingPolicy by mutableStateOf<InsurancePolicyEntity?>(null)
  var addingPolicy by mutableStateOf(false)
}

@Composable
fun rememberConsoleOverlayState(): ConsoleOverlayState = remember { ConsoleOverlayState() }

private fun sectorColor(sector: InvestmentSectorType): Color = when (sector) {
  InvestmentSectorType.EQUITIES -> ChartSlicePalette[0]
  InvestmentSectorType.GOVT_DEPOSIT_EPF -> ChartSlicePalette[1]
  InvestmentSectorType.PRIVATE_DEPOSIT_FD -> ChartSlicePalette[2]
  InvestmentSectorType.REAL_ESTATE -> ChartSlicePalette[3]
  InvestmentSectorType.COMMODITIES_GOLD -> ChartSlicePalette[4]
  InvestmentSectorType.ALTERNATIVES -> ChartSlicePalette[5]
}

fun LazyListScope.renderConsoleItems(
  consoleSummary: ConsolePortfolioSummary,
  nw: NetWorthSummary,
  currency: VaultCurrency,
  overlay: ConsoleOverlayState,
  onPrefillAsset: (Long, TransactionNature) -> Unit,
  onPrefillLoan: (Long) -> Unit,
  onPrefillInsurance: (Long) -> Unit,
) {
  // 1. Aggregated Console Header Card + Category Split Pills
  item(key = "console_header") {
    ConsoleNetWorthHeaderCard(
      nw = nw,
      summary = consoleSummary,
      currency = currency,
    )
  }

  // 2. Horizontal 3-Tab Switcher (Investments | Loans / Debts | Insurance)
  item(key = "console_tabs") {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ConsoleSectionTab.entries.forEach { tab ->
        val selected = overlay.selectedTab == tab
        val count = when (tab) {
          ConsoleSectionTab.INVESTMENTS -> consoleSummary.assets.size
          ConsoleSectionTab.LOANS -> consoleSummary.loans.size
          ConsoleSectionTab.INSURANCE -> consoleSummary.policies.size
        }
        val accent = when (tab) {
          ConsoleSectionTab.INVESTMENTS -> InvestmentYellow
          ConsoleSectionTab.LOANS -> LoanBlue
          ConsoleSectionTab.INSURANCE -> CyanMist
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (selected) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, if (selected) accent else MaterialTheme.colorScheme.outline),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { overlay.selectedTab = tab }
            .testTag("console_tab_${tab.name.lowercase()}"),
        ) {
          Box(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "${tab.label} ($count)",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }

  // 3. Selected Tab Body
  when (overlay.selectedTab) {
    ConsoleSectionTab.INVESTMENTS -> {
      item(key = "console_inv_overview") {
        ConsoleInvestmentsOverviewCard(
          summary = consoleSummary,
          currency = currency,
          onAddAsset = { overlay.addingAsset = true },
        )
      }
      if (consoleSummary.assets.isEmpty()) {
        item(key = "console_inv_empty") {
          ConsoleEmptyActionCard(
            title = "No investment assets yet",
            subtitle = "Add Mutual Funds, EPF, FDs, Gold, or Real Estate to track ROI, sector mix, and ledger contributions.",
            buttonLabel = "+ Add Investment Asset",
            buttonTag = "console_add_asset_btn",
            accent = InvestmentYellow,
            onClick = { overlay.addingAsset = true },
          )
        }
      } else {
        items(consoleSummary.assets, key = { "console_asset_${it.asset.id}" }) { analytics ->
          ConsoleAssetCard(
            analytics = analytics,
            currency = currency,
            onLogEntry = { onPrefillAsset(analytics.asset.id, TransactionNature.BUY) },
            onUpdateValuation = { overlay.valuateAsset = analytics.asset },
            onEdit = { overlay.editingAsset = analytics.asset },
          )
        }
        item(key = "console_inv_add_btn") {
          OutlinedButton(
            onClick = { overlay.addingAsset = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("console_add_asset_btn"),
          ) {
            Text("+ Add Investment Asset")
          }
        }
      }
    }

    ConsoleSectionTab.LOANS -> {
      item(key = "console_loan_overview") {
        ConsoleLoanOverviewCard(
          summary = consoleSummary,
          currency = currency,
        )
      }
      if (consoleSummary.loans.isEmpty()) {
        item(key = "console_loan_empty") {
          ConsoleEmptyActionCard(
            title = "No loan accounts yet",
            subtitle = "Add Home, Car, Personal, or Education loans to monitor payoff progress, EMI due dates, and interest paid.",
            buttonLabel = "+ Add Loan Account",
            buttonTag = "console_add_loan_btn",
            accent = LoanBlue,
            onClick = { overlay.addingLoan = true },
          )
        }
      } else {
        items(consoleSummary.loans, key = { "console_loan_${it.loan.id}" }) { loanAnalytics ->
          ConsoleLoanCard(
            analytics = loanAnalytics,
            currency = currency,
            onLogRepayment = { onPrefillLoan(loanAnalytics.loan.id) },
            onEdit = { overlay.editingLoan = loanAnalytics.loan },
          )
        }
        item(key = "console_loan_add_btn") {
          OutlinedButton(
            onClick = { overlay.addingLoan = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("console_add_loan_btn"),
          ) {
            Text("+ Add Loan Account")
          }
        }
      }
    }

    ConsoleSectionTab.INSURANCE -> {
      item(key = "console_ins_overview") {
        ConsoleInsuranceOverviewCard(
          summary = consoleSummary,
          currency = currency,
        )
      }
      if (consoleSummary.policies.isEmpty()) {
        item(key = "console_ins_empty") {
          ConsoleEmptyActionCard(
            title = "No insurance policies yet",
            subtitle = "Track Health, Term Life, Motor, and Property policies with cover totals, renewal countdowns, and one-tap premium logging.",
            buttonLabel = "+ Add Insurance Policy",
            buttonTag = "console_add_policy_btn",
            accent = CyanMist,
            onClick = { overlay.addingPolicy = true },
          )
        }
      } else {
        items(consoleSummary.policies, key = { "console_policy_${it.policy.id}" }) { policyAnalytics ->
          ConsoleInsuranceCard(
            analytics = policyAnalytics,
            currency = currency,
            onRecordPremium = { onPrefillInsurance(policyAnalytics.policy.id) },
            onEdit = { overlay.editingPolicy = policyAnalytics.policy },
          )
        }
        item(key = "console_ins_add_btn") {
          OutlinedButton(
            onClick = { overlay.addingPolicy = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("console_add_policy_btn"),
          ) {
            Text("+ Add Insurance Policy")
          }
        }
      }
    }
  }
}

@Composable
fun ConsoleDialogHost(
  overlay: ConsoleOverlayState,
  currency: VaultCurrency,
  vm: TrackerViewModel,
) {
  if (overlay.addingAsset || overlay.editingAsset != null) {
    val target = overlay.editingAsset
    InvestmentAssetEditorDialog(
      initial = target,
      currency = currency,
      onDismiss = {
        overlay.addingAsset = false
        overlay.editingAsset = null
      },
      onSave = { asset ->
        vm.saveInvestmentAsset(asset)
        overlay.addingAsset = false
        overlay.editingAsset = null
      },
      onDelete = target?.let {
        {
          vm.deleteInvestmentAsset(it.id)
          overlay.editingAsset = null
        }
      },
    )
  }

  overlay.valuateAsset?.let { asset ->
    AssetValuationUpdateDialog(
      asset = asset,
      currency = currency,
      onDismiss = { overlay.valuateAsset = null },
      onSave = { newValuePaise ->
        vm.updateAssetValuation(asset.id, newValuePaise)
        overlay.valuateAsset = null
      },
    )
  }

  if (overlay.addingLoan || overlay.editingLoan != null) {
    val target = overlay.editingLoan
    LoanAccountEditorDialog(
      initial = target,
      currency = currency,
      onDismiss = {
        overlay.addingLoan = false
        overlay.editingLoan = null
      },
      onSave = { loan ->
        vm.saveLoanAccount(loan)
        overlay.addingLoan = false
        overlay.editingLoan = null
      },
      onDelete = target?.let {
        {
          vm.deleteLoanAccount(it.id)
          overlay.editingLoan = null
        }
      },
    )
  }

  if (overlay.addingPolicy || overlay.editingPolicy != null) {
    val target = overlay.editingPolicy
    InsurancePolicyEditorDialog(
      initial = target,
      currency = currency,
      onDismiss = {
        overlay.addingPolicy = false
        overlay.editingPolicy = null
      },
      onSave = { policy ->
        vm.saveInsurancePolicy(policy)
        overlay.addingPolicy = false
        overlay.editingPolicy = null
      },
      onDelete = target?.let {
        {
          vm.deleteInsurancePolicy(it.id)
          overlay.editingPolicy = null
        }
      },
    )
  }
}

@Composable
private fun ConsoleNetWorthHeaderCard(
  nw: NetWorthSummary,
  summary: ConsolePortfolioSummary,
  currency: VaultCurrency,
) {
  TrackerCard {
    Text(
      text = "Asset, Debt & Insurance Console",
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(2.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Bottom,
    ) {
      Column {
        Text(
          text = "Net Worth",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = CurrencyFormatter.formatPaise(nw.netWorthPaise, currency, forceDecimals = true),
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
          color = if (nw.netWorthPaise >= 0L) ElectricMint else CoralCrimson,
        )
      }
      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = "Assets ${CurrencyFormatter.formatPaise(nw.assetsPaise, currency, forceDecimals = true)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "Liabilities ${CurrencyFormatter.formatPaise(nw.liabilitiesPaise, currency, forceDecimals = true)}",
          style = MaterialTheme.typography.labelSmall,
          color = if (nw.liabilitiesPaise > 0L) CoralCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(Modifier.height(10.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ConsoleSplitPill(
        label = "Investments",
        value = CurrencyFormatter.formatPaise(summary.totalInvestmentValuePaise, currency, forceDecimals = true),
        sub = CurrencyFormatter.formatPercent(summary.overallInvestmentRoiPct, decimals = 1, showPlus = true) + " ROI",
        accent = InvestmentYellow,
        modifier = Modifier.weight(1f),
      )
      ConsoleSplitPill(
        label = "Cover",
        value = CurrencyFormatter.formatPaise(summary.totalSumAssuredPaise, currency, forceDecimals = true),
        sub = "${summary.policies.count { it.policy.isActive }} active",
        accent = CyanMist,
        modifier = Modifier.weight(1f),
      )
      ConsoleSplitPill(
        label = "Active Debt",
        value = CurrencyFormatter.formatPaise(summary.totalLoanOutstandingPaise, currency, forceDecimals = true),
        sub = "${summary.loans.count { !it.loan.isClosed }} open",
        accent = LoanBlue,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun ConsoleSplitPill(
  label: String,
  value: String,
  sub: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.background,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
  ) {
    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = sub,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun ConsoleInvestmentsOverviewCard(
  summary: ConsolePortfolioSummary,
  currency: VaultCurrency,
  onAddAsset: () -> Unit,
) {
  val gain = summary.totalInvestmentGainPaise
  val gainColor = if (gain >= 0L) ElectricMint else CoralCrimson
  TrackerCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Portfolio & Sector Mix",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = InvestmentYellow,
      )
      TextButton(onClick = onAddAsset) { Text("+ Asset") }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ConsoleStatCell(
        label = "Contributed",
        value = CurrencyFormatter.formatPaise(summary.totalInvestmentContributedPaise, currency, forceDecimals = true),
        modifier = Modifier.weight(1f),
      )
      ConsoleStatCell(
        label = "Current Value",
        value = CurrencyFormatter.formatPaise(summary.totalInvestmentValuePaise, currency, forceDecimals = true),
        modifier = Modifier.weight(1f),
      )
      ConsoleStatCell(
        label = "Gain / ROI",
        value = (if (gain >= 0L) "+" else "−") + CurrencyFormatter.formatPaise(abs(gain), currency, forceDecimals = true),
        valueColor = gainColor,
        modifier = Modifier.weight(1f),
      )
    }

    if (summary.sectorAllocations.isNotEmpty() && summary.totalInvestmentValuePaise > 0L) {
      Spacer(Modifier.height(10.dp))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(10.dp)
          .clip(RoundedCornerShape(5.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant),
      ) {
        summary.sectorAllocations.forEach { sec ->
          val weight = (sec.allocationPct / 100.0).toFloat().coerceAtLeast(0.01f)
          Box(
            modifier = Modifier
              .weight(weight)
              .fillMaxHeight()
              .background(sectorColor(sec.sector)),
          )
        }
      }
      Spacer(Modifier.height(8.dp))
      summary.sectorAllocations.forEachIndexed { idx, sec ->
        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(10.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(sectorColor(sec.sector)),
          )
          Spacer(Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${sec.sector.icon} ${sec.sector.label} (${sec.assets.size})",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
              text = "ROI ${CurrencyFormatter.formatPercent(sec.roiPct, decimals = 1, showPlus = true)}",
              style = MaterialTheme.typography.labelSmall,
              color = if (sec.totalGainPaise >= 0L) ElectricMint else CoralCrimson,
            )
          }
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = CurrencyFormatter.formatPaise(sec.totalValuePaise, currency, forceDecimals = true),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = CurrencyFormatter.formatPercent(sec.allocationPct, decimals = 1),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConsoleAssetCard(
  analytics: AssetAnalytics,
  currency: VaultCurrency,
  onLogEntry: () -> Unit,
  onUpdateValuation: () -> Unit,
  onEdit: () -> Unit,
) {
  val asset = analytics.asset
  val gain = analytics.absoluteGainPaise
  val gainColor = if (gain >= 0L) ElectricMint else CoralCrimson
  val roiText = CurrencyFormatter.formatPercent(analytics.roiPct, decimals = 2, showPlus = true)
  val sign = if (gain >= 0L) "+" else "−"
  TrackerCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${asset.sectorType.icon} ${asset.name}" + if (!asset.isActive) " (Inactive)" else "",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = if (asset.isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val meta = listOfNotNull(
          asset.sectorType.label,
          asset.subType.takeIf { it.isNotBlank() },
          asset.institution.takeIf { it.isNotBlank() },
          asset.identifier?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        Text(
          text = meta,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = gainColor.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, gainColor.copy(alpha = 0.5f)),
      ) {
        Text(
          text = "$roiText ROI",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = gainColor,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }

    Spacer(Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      ConsoleStatCell(
        label = "Current Value",
        value = CurrencyFormatter.formatPaise(asset.currentValuePaise, currency, forceDecimals = true),
        modifier = Modifier.weight(1f),
      )
      ConsoleStatCell(
        label = "Contributed",
        value = CurrencyFormatter.formatPaise(analytics.contributedPaise, currency, forceDecimals = true),
        modifier = Modifier.weight(1f),
      )
      ConsoleStatCell(
        label = "Net Gain",
        value = "$sign${CurrencyFormatter.formatPaise(abs(gain), currency, forceDecimals = true)}",
        valueColor = gainColor,
        modifier = Modifier.weight(1f),
      )
    }

    val extraParts = buildList {
      if (analytics.allocationPct > 0.0) add("Weight ${CurrencyFormatter.formatPercent(analytics.allocationPct, decimals = 1)}")
      if (asset.units != null) add("Units: ${asset.units}")
      if (analytics.redeemedPaise > 0L) add("Redeemed ${CurrencyFormatter.formatPaise(analytics.redeemedPaise, currency, forceDecimals = true)}")
      if (analytics.yieldPaise > 0L) add("Yield ${CurrencyFormatter.formatPaise(analytics.yieldPaise, currency, forceDecimals = true)}")
      add("${analytics.linkedTxCount} linked entries")
    }
    Spacer(Modifier.height(6.dp))
    Text(
      text = extraParts.joinToString(" · "),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(8.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Button(
        onClick = onLogEntry,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier.heightIn(min = 40.dp).testTag("console_asset_log_${asset.id}"),
      ) {
        Text("Log Buy/Sell", style = MaterialTheme.typography.labelMedium)
      }
      OutlinedButton(
        onClick = onUpdateValuation,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier.heightIn(min = 40.dp).testTag("console_asset_val_${asset.id}"),
      ) {
        Text("Update Value", style = MaterialTheme.typography.labelMedium)
      }
      OutlinedButton(
        onClick = onEdit,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier.heightIn(min = 40.dp).testTag("console_asset_edit_${asset.id}"),
      ) {
        Text("Edit", style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@Composable
private fun ConsoleLoanOverviewCard(
  summary: ConsolePortfolioSummary,
  currency: VaultCurrency,
) {
  TrackerCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Debt Payoff Overview",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = LoanBlue,
      )
      Text(
        text = "${CurrencyFormatter.formatPercent(summary.overallLoanPayoffPct, decimals = 1)} paid off",
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = LoanBlue,
      )
    }
    Spacer(Modifier.height(8.dp))
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(8.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth((summary.overallLoanPayoffPct / 100.0).toFloat().coerceIn(0f, 1f))
          .fillMaxHeight()
          .clip(RoundedCornerShape(4.dp))
          .background(if (summary.totalLoanOutstandingPaise <= 0L && summary.loans.isNotEmpty()) ElectricMint else LoanBlue),
      )
    }
    Spacer(Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      ConsoleStatCell(
        label = "Sanctioned",
        value = CurrencyFormatter.formatPaise(summary.totalLoanSanctionedPaise, currency, forceDecimals = true),
        modifier = Modifier.weight(1f),
      )
      ConsoleStatCell(
        label = "Paid So Far",
        value = CurrencyFormatter.formatPaise(summary.totalLoanPaidPaise, currency, forceDecimals = true),
        valueColor = ElectricMint,
        modifier = Modifier.weight(1f),
      )
      ConsoleStatCell(
        label = "Outstanding",
        value = CurrencyFormatter.formatPaise(summary.totalLoanOutstandingPaise, currency, forceDecimals = true),
        valueColor = if (summary.totalLoanOutstandingPaise > 0L) CoralCrimson else ElectricMint,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConsoleLoanCard(
  analytics: LoanAnalytics,
  currency: VaultCurrency,
  onLogRepayment: () -> Unit,
  onEdit: () -> Unit,
) {
  val loan = analytics.loan
  val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
  val statusColor = if (loan.isClosed) ElectricMint else LoanBlue
  val dueLabel = when {
    loan.isClosed -> "Settled / Closed"
    analytics.daysUntilNextEmi == null -> null
    analytics.daysUntilNextEmi == 0 -> "EMI due today"
    analytics.daysUntilNextEmi == 1 -> "EMI due tomorrow"
    else -> "Next EMI in ${analytics.daysUntilNextEmi}d (${analytics.nextEmiDueMillis?.let { dateFmt.format(Date(it)) } ?: ""})"
  }

  TrackerCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${loan.loanType.icon} ${loan.name}",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = statusColor,
        )
        val meta = listOfNotNull(
          loan.loanType.label,
          loan.institution.takeIf { it.isNotBlank() },
          loan.accountNumber?.takeIf { it.isNotBlank() }?.let { "#$it" },
          "${loan.tenureMonths} mo",
        ).joinToString(" · ")
        Text(
          text = meta,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = statusColor.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
      ) {
        Text(
          text = if (loan.isClosed) "Closed" else "${loan.interestRate}% p.a.",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = statusColor,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }

    Spacer(Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Payoff progress",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = CurrencyFormatter.formatPercent(analytics.payoffProgressPct, decimals = 1),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = statusColor,
      )
    }
    Spacer(Modifier.height(4.dp))
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(7.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth((analytics.payoffProgressPct / 100.0).toFloat().coerceIn(0f, 1f))
          .fillMaxHeight()
          .clip(RoundedCornerShape(4.dp))
          .background(statusColor),
      )
    }

    Spacer(Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      ConsoleStatCell(
        label = "Sanctioned",
        value = CurrencyFormatter.formatPaise(loan.totalSanctionedPaise, currency, forceDecimals = true),
        modifier = Modifier.weight(1f),
      )
      ConsoleStatCell(
        label = "Paid So Far",
        value = CurrencyFormatter.formatPaise(analytics.paidSoFarPaise, currency, forceDecimals = true),
        valueColor = ElectricMint,
        modifier = Modifier.weight(1f),
      )
      ConsoleStatCell(
        label = "Outstanding",
        value = CurrencyFormatter.formatPaise(loan.currentOutstandingPaise, currency, forceDecimals = true),
        valueColor = if (loan.isClosed) ElectricMint else CoralCrimson,
        modifier = Modifier.weight(1f),
      )
    }

    Spacer(Modifier.height(6.dp))
    val ledgerSummary = buildList {
      if (loan.emiAmountPaise > 0L) add("EMI ${CurrencyFormatter.formatPaise(loan.emiAmountPaise, currency, forceDecimals = true)}")
      if (dueLabel != null) add(dueLabel)
      if (analytics.interestPaidFromTxPaise > 0L) {
        add("Interest logged ${CurrencyFormatter.formatPaise(analytics.interestPaidFromTxPaise, currency, forceDecimals = true)}")
      }
      add("${analytics.linkedTxCount} entries")
    }.joinToString(" · ")
    Text(
      text = ledgerSummary,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(8.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (!loan.isClosed) {
        Button(
          onClick = onLogRepayment,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier = Modifier.heightIn(min = 40.dp).testTag("console_loan_repay_${loan.id}"),
        ) {
          Text("Log Repayment", style = MaterialTheme.typography.labelMedium)
        }
      }
      OutlinedButton(
        onClick = onEdit,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier.heightIn(min = 40.dp).testTag("console_loan_edit_${loan.id}"),
      ) {
        Text("Edit", style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@Composable
private fun ConsoleInsuranceOverviewCard(
  summary: ConsolePortfolioSummary,
  currency: VaultCurrency,
) {
  TrackerCard {
    Text(
      text = "Protection & Coverage Summary",
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
      color = CyanMist,
    )
    Spacer(Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      ConsoleStatCell(
        label = "Term / Life Cover",
        value = CurrencyFormatter.formatPaise(summary.lifeCoverPaise, currency, forceDecimals = true),
        modifier = Modifier.weight(1f),
      )
      ConsoleStatCell(
        label = "Health Cover",
        value = CurrencyFormatter.formatPaise(summary.healthCoverPaise, currency, forceDecimals = true),
        modifier = Modifier.weight(1f),
      )
      ConsoleStatCell(
        label = "Annual Premium",
        value = CurrencyFormatter.formatPaise(summary.annualizedPremiumPaise, currency, forceDecimals = true),
        valueColor = CyanMist,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConsoleInsuranceCard(
  analytics: InsuranceAnalytics,
  currency: VaultCurrency,
  onRecordPremium: () -> Unit,
  onEdit: () -> Unit,
) {
  val policy = analytics.policy
  val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
  val badgeText = when {
    !policy.isActive -> "Inactive"
    analytics.isOverdue -> "Overdue ${abs(analytics.daysUntilDue)}d"
    analytics.daysUntilDue == 0L -> "Due today"
    analytics.isDueSoon -> "Due in ${analytics.daysUntilDue}d"
    else -> "Due in ${analytics.daysUntilDue}d"
  }
  val badgeColor = when {
    !policy.isActive -> MaterialTheme.colorScheme.onSurfaceVariant
    analytics.isOverdue -> CoralCrimson
    analytics.isDueSoon -> WarmAmber
    else -> ElectricMint
  }

  TrackerCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${policy.insuranceType.icon} ${policy.policyName}",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = CyanMist,
        )
        val meta = listOfNotNull(
          policy.insuranceType.label,
          policy.provider.takeIf { it.isNotBlank() },
          policy.policyNumber.takeIf { it.isNotBlank() }?.let { "#$it" },
        ).joinToString(" · ")
        Text(
          text = meta,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = badgeColor.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
      ) {
        Text(
          text = badgeText,
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = badgeColor,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }

    Spacer(Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      ConsoleStatCell(
        label = "Sum Assured",
        value = CurrencyFormatter.formatPaise(policy.sumAssuredPaise, currency, forceDecimals = true),
        modifier = Modifier.weight(1f),
      )
      ConsoleStatCell(
        label = "Premium (${policy.premiumFrequency.label})",
        value = CurrencyFormatter.formatPaise(policy.premiumAmountPaise, currency, forceDecimals = true),
        modifier = Modifier.weight(1f),
      )
      ConsoleStatCell(
        label = "Paid in Ledger",
        value = CurrencyFormatter.formatPaise(analytics.totalPremiumsPaidPaise, currency, forceDecimals = true),
        valueColor = ElectricMint,
        modifier = Modifier.weight(1f),
      )
    }

    Spacer(Modifier.height(6.dp))
    val datesLine = buildList {
      add("Next due: ${dateFmt.format(Date(policy.dueDate))}")
      add("Last paid: ${policy.lastPaidDate?.let { dateFmt.format(Date(it)) } ?: "None"}")
      add("Expiry: ${dateFmt.format(Date(policy.expiryDate))}")
    }.joinToString(" · ")
    Text(
      text = datesLine,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(8.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Button(
        onClick = onRecordPremium,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        colors = ButtonDefaults.buttonColors(containerColor = CyanMist, contentColor = Color.Black),
        modifier = Modifier.heightIn(min = 40.dp).testTag("console_policy_pay_${policy.id}"),
      ) {
        Text("Record Premium Paid", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
      }
      OutlinedButton(
        onClick = onEdit,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier.heightIn(min = 40.dp).testTag("console_policy_edit_${policy.id}"),
      ) {
        Text("Edit", style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@Composable
private fun ConsoleStatCell(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(8.dp),
    color = MaterialTheme.colorScheme.background,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
  ) {
    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = valueColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun ConsoleEmptyActionCard(
  title: String,
  subtitle: String,
  buttonLabel: String,
  buttonTag: String,
  accent: Color,
  onClick: () -> Unit,
) {
  TrackerCard {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
      color = accent,
    )
    Spacer(Modifier.height(4.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(10.dp))
    Button(
      onClick = onClick,
      modifier = Modifier.heightIn(min = 48.dp).testTag(buttonTag),
    ) {
      Text(buttonLabel)
    }
  }
}
