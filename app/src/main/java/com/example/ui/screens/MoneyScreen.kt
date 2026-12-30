package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountKind
import com.example.data.local.CategoryType
import com.example.data.local.isInvestmentAccount
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.domain.ConsoleEngine
import com.example.domain.EntityInvestmentSummary
import com.example.domain.EntityLoanSummary
import com.example.domain.InvestmentAccountHolding
import com.example.domain.LedgerEngine
import com.example.domain.PortfolioEngine
import com.example.ui.components.CategoryPieWithLegend
import com.example.ui.components.DonutSliceItem
import com.example.ui.components.TrackerCard
import com.example.ui.components.TrackerDonutChart
import com.example.ui.components.TrackerNetWorthLineChart
import com.example.ui.theme.ChartSlicePalette
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.InvestmentYellow
import com.example.ui.theme.LoanBlue
import com.example.ui.viewmodel.MoneySubTab
import com.example.ui.viewmodel.TrackerUiState
import com.example.ui.viewmodel.TrackerViewModel
import java.text.SimpleDateFormat
import java.time.YearMonth
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private enum class MoneyCardVisual {
  CHART,
  TABLE,
}

private val MoneyBrightGreen = Color(0xFF00E676)

@Composable
fun MoneyScreen(
  state: TrackerUiState,
  vm: TrackerViewModel,
  onOpenAccountEntries: (Long) -> Unit,
  onOpenSettleEntry: (debtorId: Long, creditorId: Long, amountPaise: Long) -> Unit,
  onOpenAddEntry: () -> Unit = {},
  onOpenCalculators: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val snapshot = state.snapshot
  val currency = state.settings.currency
  val meId = snapshot.selfPerson?.id ?: 0L
  val balances = remember(snapshot) { LedgerEngine.balances(snapshot) }
  val dues = remember(snapshot) { LedgerEngine.dues(snapshot) }
  val nw = remember(snapshot) { PortfolioEngine.netWorth(snapshot) }
  val consoleSummary = remember(snapshot) { ConsoleEngine.summarize(snapshot) }
  val invHoldings = remember(snapshot) { PortfolioEngine.investmentAccountHoldings(snapshot) }
  val entityInvSummaries = remember(snapshot) { PortfolioEngine.entityInvestmentSummaries(snapshot) }
  val entityLoanSummaries = remember(snapshot) { PortfolioEngine.entityLoanSummaries(snapshot) }

  val consoleOverlay = rememberConsoleOverlayState()
  var myAccountsVisual by remember { mutableStateOf<MoneyCardVisual?>(null) }
  val entityVisuals = remember { mutableStateMapOf<Long, MoneyCardVisual?>() }
  var placeholderOtherVisual by remember { mutableStateOf<MoneyCardVisual?>(null) }
  var valuationSubId by remember { mutableStateOf<Long?>(null) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 96.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Top Investments / Net Worth toggle bar matching reference design
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          MoneySubTab.entries.forEach { tab ->
            val selected = state.moneySubTab == tab
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (selected) MoneyBrightGreen else MaterialTheme.colorScheme.surface,
              border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { vm.setMoneySubTab(tab) }
                .testTag("money_tab_${tab.name.lowercase()}"),
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 12.dp)) {
                Text(
                  text = tab.label,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }

      when (state.moneySubTab) {
        MoneySubTab.CONSOLE -> {
          renderConsoleItems(
            consoleSummary = consoleSummary,
            nw = nw,
            currency = currency,
            overlay = consoleOverlay,
            onPrefillAsset = { assetId, nature ->
              vm.prefillAssetTransaction(assetId, nature)
              onOpenAddEntry()
            },
            onPrefillLoan = { loanId ->
              vm.prefillLoanRepayment(loanId)
              onOpenAddEntry()
            },
            onPrefillInsurance = { policyId ->
              vm.prefillInsurancePremium(policyId)
              onOpenAddEntry()
            },
          )
        }

        MoneySubTab.INVESTMENTS -> {
          val myAccounts = snapshot.accounts.filter {
            it.ownerPersonId == meId && (!it.archived || (balances[it.id] ?: 0L) != 0L)
          }
          val myHoldingById = invHoldings.associateBy { it.account.id }
          val myPortfolioBasis = invHoldings.sumOf {
            if (it.currentBalancePaise > 0L) it.currentBalancePaise else (it.investedPaise - it.withdrawnPaise).coerceAtLeast(0L)
          } + entityInvSummaries.sumOf {
            if (it.netBalancePaise > 0L) it.netBalancePaise else (it.putInPaise - it.gotBackPaise).coerceAtLeast(0L)
          }

          // 1. My Accounts card with [Chart] [Table]
          item {
            val totalMyBalance = myAccounts.sumOf { balances[it.id] ?: 0L }
            val myInvAccountsCount = invHoldings.size
            val totalProfit = invHoldings.sumOf { if (it.withdrawnPaise > it.investedPaise) it.pnlPaise else 0L }
            TrackerCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "My Accounts",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MoneyBrightGreen,
                  )
                  Text(
                    text = if (myAccounts.isEmpty()) {
                      "No accounts added yet"
                    } else {
                      "${myAccounts.size} account(s) · Balance ${CurrencyFormatter.formatPaise(totalMyBalance, currency, forceDecimals = true)}" +
                        if (myInvAccountsCount > 0 && totalProfit > 0L) {
                          " · Profit +${CurrencyFormatter.formatPaise(totalProfit, currency, forceDecimals = true)}"
                        } else ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  MoneyPillButton(
                    label = "Chart",
                    selected = myAccountsVisual == MoneyCardVisual.CHART,
                    onClick = {
                      myAccountsVisual = if (myAccountsVisual == MoneyCardVisual.CHART) null else MoneyCardVisual.CHART
                    },
                    modifier = Modifier.testTag("my_accounts_chart_btn"),
                  )
                  MoneyPillButton(
                    label = "Table",
                    selected = myAccountsVisual == MoneyCardVisual.TABLE,
                    onClick = {
                      myAccountsVisual = if (myAccountsVisual == MoneyCardVisual.TABLE) null else MoneyCardVisual.TABLE
                    },
                    modifier = Modifier.testTag("my_accounts_table_btn"),
                  )
                }
              }

              if (myAccountsVisual == MoneyCardVisual.CHART) {
                Spacer(Modifier.height(10.dp))
                val pieSlices = buildList {
                  invHoldings.forEachIndexed { idx, h ->
                    val valPaise = if (h.currentBalancePaise > 0L) h.currentBalancePaise else h.investedPaise
                    if (valPaise > 0L) {
                      add(
                        DonutSliceItem(
                          name = "${h.account.icon} ${h.account.name}",
                          valuePaise = valPaise,
                          color = ChartSlicePalette[idx % ChartSlicePalette.size],
                        ),
                      )
                    }
                  }
                  if (isEmpty()) {
                    myAccounts.forEachIndexed { idx, acc ->
                      val bal = (balances[acc.id] ?: 0L).coerceAtLeast(0L)
                      if (bal > 0L) {
                        add(
                          DonutSliceItem(
                            name = "${acc.icon} ${acc.name}",
                            valuePaise = bal,
                            color = ChartSlicePalette[idx % ChartSlicePalette.size],
                          ),
                        )
                      }
                    }
                  }
                }
                CategoryPieWithLegend(
                  items = pieSlices,
                  currency = currency,
                  emptyLabel = "No investment or account balances to chart yet.",
                )
              } else if (myAccountsVisual == MoneyCardVisual.TABLE) {
                Spacer(Modifier.height(10.dp))
                if (myAccounts.isEmpty() && nw.holdings.isEmpty()) {
                  Text(
                    text = "No accounts added yet. Add accounts in Setup or from the Entry screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  MyAccountsInvestmentTable(
                    myAccounts = myAccounts,
                    balances = balances,
                    holdingById = myHoldingById,
                    portfolioBasisPaise = myPortfolioBasis,
                    currency = currency,
                    onOpenAccount = onOpenAccountEntries,
                  )
                }
              }
            }
          }

          // 2. Non-Loan Entities ("Other Account" style cards with Profit & Holdings %)
          if (entityInvSummaries.isEmpty()) {
            item {
              TrackerCard {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "Other Account",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = MoneyBrightGreen,
                    )
                    Text(
                      text = "External entities, brokers & non-loan accounts appear here.",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoneyPillButton(
                      label = "Chart",
                      selected = placeholderOtherVisual == MoneyCardVisual.CHART,
                      onClick = {
                        placeholderOtherVisual = if (placeholderOtherVisual == MoneyCardVisual.CHART) null else MoneyCardVisual.CHART
                      },
                    )
                    MoneyPillButton(
                      label = "Table",
                      selected = placeholderOtherVisual == MoneyCardVisual.TABLE,
                      onClick = {
                        placeholderOtherVisual = if (placeholderOtherVisual == MoneyCardVisual.TABLE) null else MoneyCardVisual.TABLE
                      },
                    )
                  }
                }
                if (placeholderOtherVisual != null) {
                  Spacer(Modifier.height(8.dp))
                  Text(
                    text = "No other entities added yet. Add an entity in Setup or Entry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          } else {
            items(entityInvSummaries, key = { "entity_inv_${it.entity.id}" }) { summary ->
              val currentVisual = entityVisuals[summary.entity.id]
              val due = dues.firstOrNull {
                (it.debtorId == summary.entity.id && it.creditorId == meId) ||
                  (it.creditorId == summary.entity.id && it.debtorId == meId)
              }
              NonLoanEntityCard(
                summary = summary,
                dueAmountPaise = due?.let { if (it.debtorId == summary.entity.id) it.amountPaise else -it.amountPaise },
                selectedVisual = currentVisual,
                currency = currency,
                onToggleVisual = { target ->
                  entityVisuals[summary.entity.id] = if (currentVisual == target) null else target
                },
                onOpenAccount = onOpenAccountEntries,
                onSettle = due?.let { d -> { onOpenSettleEntry(d.debtorId, d.creditorId, d.amountPaise) } },
              )
            }
          }

          // 3. Loan Entities & Self Loan Accounts (full Loan Statistics)
          val selfLoanAccounts = myAccounts.filter { it.kind == AccountKind.LOAN }
          if (entityLoanSummaries.isNotEmpty() || selfLoanAccounts.isNotEmpty()) {
            item {
              Text(
                text = "Loans & Lending Statistics",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = LoanBlue,
                modifier = Modifier.padding(top = 4.dp),
              )
            }

            items(entityLoanSummaries, key = { "entity_loan_${it.entity.id}" }) { loanSummary ->
              LoanEntityStatsCard(
                summary = loanSummary,
                currency = currency,
                onOpenAccount = onOpenAccountEntries,
                onSettle = if (loanSummary.netOutstandingPaise != 0L) {
                  {
                    if (loanSummary.netOutstandingPaise > 0L) {
                      onOpenSettleEntry(loanSummary.entity.id, meId, loanSummary.netOutstandingPaise)
                    } else {
                      onOpenSettleEntry(meId, loanSummary.entity.id, abs(loanSummary.netOutstandingPaise))
                    }
                  }
                } else null,
              )
            }

            items(selfLoanAccounts, key = { "self_loan_acc_${it.id}" }) { loanAcc ->
              val bal = balances[loanAcc.id] ?: 0L
              TrackerCard {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenAccountEntries(loanAcc.id) },
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "${loanAcc.icon} ${loanAcc.name} (Loan Account)",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = LoanBlue,
                    )
                    Text(
                      text = "Opening ${CurrencyFormatter.formatPaise(loanAcc.openingBalancePaise, currency, forceDecimals = true)} · Tap for ledger",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Text(
                    text = CurrencyFormatter.formatPaise(bal, currency, forceDecimals = true),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (bal < 0L) CoralCrimson else ElectricMint,
                  )
                }
              }
            }
          }

          // 4. Investment Category Valuations & Financial Calculators shortcut
          item {
            val invSubs = snapshot.subCategories.filter {
              snapshot.categoryMap[it.categoryId]?.type == CategoryType.INVESTMENT
            }
            val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
            if (nw.holdings.isNotEmpty() || invSubs.isNotEmpty()) {
              TrackerCard {
                Text(
                  text = "Investment Valuations",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                Spacer(Modifier.height(6.dp))
                if (nw.holdings.isEmpty()) {
                  Text(
                    text = "Set current market values for Investment sub-categories or transfer into investment accounts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                } else {
                  nw.holdings.forEachIndexed { idx, h ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    val gain = h.currentValuePaise - h.investedPaise
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text("${h.sub.icon} ${h.sub.name}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                        Text(
                          text = "Put in ${CurrencyFormatter.formatPaise(h.investedPaise, currency, forceDecimals = true)} · ${if (gain >= 0L) "Profit" else "Loss"} ${CurrencyFormatter.formatPaise(abs(gain), currency, forceDecimals = true)}",
                          style = MaterialTheme.typography.labelSmall,
                          color = if (gain >= 0L) ElectricMint else CoralCrimson,
                        )
                        Text(
                          text = h.valuedAtMillis?.let { "Value as of ${dateFmt.format(Date(it))}" } ?: "Value not updated yet",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      Text(
                        text = CurrencyFormatter.formatPaise(h.currentValuePaise, currency, forceDecimals = true),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      )
                      Spacer(Modifier.width(8.dp))
                      OutlinedButton(
                        onClick = { valuationSubId = h.sub.id },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                      ) {
                        Text("Update", style = MaterialTheme.typography.labelMedium)
                      }
                    }
                  }
                }
                if (invSubs.isNotEmpty()) {
                  Spacer(Modifier.height(8.dp))
                  OutlinedButton(onClick = { valuationSubId = invSubs.first().id }) {
                    Text("Set a current value")
                  }
                }
              }
            }
          }

          item {
            TrackerCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Financial calculators", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                  Text(
                    text = "Normal, SIP, and Loan Interest calculators.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = onOpenCalculators) {
                  Text("Open")
                }
              }
            }
          }
        }

        MoneySubTab.NET_WORTH -> {
          item {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text("Net worth", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(
                text = CurrencyFormatter.formatPaise(nw.netWorthPaise, currency, forceDecimals = true),
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
              )
            }
          }

          item {
            TrackerCard {
              KeyValRow("Assets", CurrencyFormatter.formatPaise(nw.assetsPaise, currency, forceDecimals = true), bold = true)
              Spacer(Modifier.height(4.dp))
              KeyValRow("Cash and bank", CurrencyFormatter.formatPaise(nw.cashPaise, currency, forceDecimals = true))
              KeyValRow(
                label = "Investments",
                value = CurrencyFormatter.formatPaise(nw.investmentsPaise, currency, forceDecimals = true),
                valueColor = InvestmentYellow,
              )
              if (nw.consoleInvestmentsPaise > 0L) {
                KeyValRow(
                  label = "   Console setup assets",
                  value = CurrencyFormatter.formatPaise(nw.consoleInvestmentsPaise, currency, forceDecimals = true),
                  muted = true,
                )
              }
              KeyValRow("Owed to you", CurrencyFormatter.formatPaise(nw.receivablePaise, currency, forceDecimals = true))
            }
          }

          item {
            TrackerCard {
              KeyValRow("Liabilities", CurrencyFormatter.formatPaise(nw.liabilitiesPaise, currency, forceDecimals = true), bold = true)
              Spacer(Modifier.height(4.dp))
              KeyValRow("Credit cards / overdraft", CurrencyFormatter.formatPaise(nw.cardAndOverdraftPaise, currency, forceDecimals = true))
              KeyValRow(
                label = "Loans and dues you owe",
                value = CurrencyFormatter.formatPaise(nw.payablePaise, currency, forceDecimals = true),
                valueColor = LoanBlue,
              )
              if (nw.consoleLoanDebtPaise > 0L) {
                KeyValRow(
                  label = "   Loan accounts",
                  value = CurrencyFormatter.formatPaise(nw.consoleLoanDebtPaise, currency, forceDecimals = true),
                  muted = true,
                )
              }
              nw.dues.filter { it.debtorId == meId }.forEach { d ->
                val lender = snapshot.personMap[d.creditorId]?.name ?: "?"
                KeyValRow(
                  label = "   $lender",
                  value = CurrencyFormatter.formatPaise(d.amountPaise, currency, forceDecimals = true),
                  muted = true,
                )
              }
            }
          }

          item {
            TrackerCard {
              Text("What you own", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
              Spacer(Modifier.height(10.dp))
              val assetSlices = buildList {
                add(DonutSliceItem("Cash and bank", nw.cashPaise))
                add(DonutSliceItem("Owed to you", nw.receivablePaise))
                nw.accountHoldings.forEach { accHolding ->
                  add(DonutSliceItem("${accHolding.account.icon} ${accHolding.account.name}", accHolding.currentBalancePaise))
                }
                nw.holdings.forEach { h ->
                  add(DonutSliceItem("${h.sub.icon} ${h.sub.name}", h.currentValuePaise))
                }
                snapshot.investmentAssets.filter { it.isActive && it.currentValuePaise > 0L }.forEach { asset ->
                  add(DonutSliceItem("${asset.sectorType.icon} ${asset.name}", asset.currentValuePaise))
                }
              }
              TrackerDonutChart(items = assetSlices, currency = currency)
            }
          }

          item {
            val currentYear = remember { YearMonth.now().year }
            val years = remember(currentYear) { (2022..maxOf(2022, currentYear)).toList() }
            val trend = remember(snapshot, nw, years, currentYear) {
              years.map { yr ->
                if (yr == currentYear) nw.netWorthPaise
                else PortfolioEngine.netWorth(snapshot, LedgerEngine.monthEndMillis(YearMonth.of(yr, 12))).netWorthPaise
              }
            }
            TrackerCard {
              Text("Net worth trend (yearly)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
              Spacer(Modifier.height(8.dp))
              TrackerNetWorthLineChart(
                labels = years.map { it.toString() },
                valuesPaise = trend,
                currency = currency,
              )
              Spacer(Modifier.height(4.dp))
              Text(
                text = "Yearly net worth from 2022 (opening balances included).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          item {
            val invSubs = snapshot.subCategories.filter {
              snapshot.categoryMap[it.categoryId]?.type == CategoryType.INVESTMENT
            }
            val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            TrackerCard {
              Text("Investments", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
              Spacer(Modifier.height(6.dp))
              if (nw.accountHoldings.isEmpty() && nw.holdings.isEmpty()) {
                Text(
                  text = "No investments recorded. Transfer into an Investment / Demat / Deposit account or log an investment entry.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              } else {
                nw.accountHoldings.forEachIndexed { idx, accH ->
                  if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                  val pct = accH.returnPct
                  val statusText = when {
                    pct == null -> "Active holding · ${accH.account.kind.label} · ${CurrencyFormatter.formatPercent(accH.holdingsPct, decimals = 2)} share"
                    accH.isProfit -> {
                      val pctStr = CurrencyFormatter.formatPercent(pct, decimals = 2, showPlus = true)
                      "Interest generated: $pctStr (+${CurrencyFormatter.formatPaise(accH.pnlPaise, currency, forceDecimals = true)})"
                    }
                    accH.isLoss -> {
                      val pctStr = CurrencyFormatter.formatPercent(pct, decimals = 2, showPlus = true)
                      "Loss of money: $pctStr (${CurrencyFormatter.formatPaise(accH.pnlPaise, currency, forceDecimals = true)})"
                    }
                    else -> "Break-even: 0.00%"
                  }
                  val statusColor = when {
                    pct == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    accH.isProfit -> ElectricMint
                    accH.isLoss -> CoralCrimson
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                  }
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clickable { onOpenAccountEntries(accH.account.id) }
                      .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "${accH.account.icon} ${accH.account.name}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                      )
                      Text(
                        text = "Put in ${CurrencyFormatter.formatPaise(accH.investedPaise, currency, forceDecimals = true)} · Taken out ${CurrencyFormatter.formatPaise(accH.withdrawnPaise, currency, forceDecimals = true)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = statusColor,
                      )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                      text = CurrencyFormatter.formatPaise(accH.currentBalancePaise, currency, forceDecimals = true),
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                  }
                }

                if (nw.accountHoldings.isNotEmpty() && nw.holdings.isNotEmpty()) {
                  HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }

                nw.holdings.forEachIndexed { idx, h ->
                  if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                  val gain = h.currentValuePaise - h.investedPaise
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("${h.sub.icon} ${h.sub.name}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                      Text(
                        text = "Put in ${CurrencyFormatter.formatPaise(h.investedPaise, currency, forceDecimals = true)} · ${if (gain >= 0L) "gain" else "loss"} ${CurrencyFormatter.formatPaise(abs(gain), currency, forceDecimals = true)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (gain >= 0L) ElectricMint else CoralCrimson,
                      )
                      Text(
                        text = h.valuedAtMillis?.let { "Value as of ${dateFmt.format(Date(it))}" } ?: "Value not updated yet",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    Text(
                      text = CurrencyFormatter.formatPaise(h.currentValuePaise, currency, forceDecimals = true),
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                      onClick = { valuationSubId = h.sub.id },
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                      Text("Update", style = MaterialTheme.typography.labelMedium)
                    }
                  }
                }
              }
              if (invSubs.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { valuationSubId = invSubs.first().id }) {
                  Text("Set a current value")
                }
              }
            }
          }

          item {
            TrackerCard {
              Text("Financial calculators", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
              Spacer(Modifier.height(4.dp))
              Text(
                text = "Plan investments and repayments with Normal, SIP, and Loan Interest calculators.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(Modifier.height(8.dp))
              OutlinedButton(onClick = onOpenCalculators) {
                Text("Open Calculators")
              }
            }
          }
        }
      }
    }
  }

  ConsoleDialogHost(
    overlay = consoleOverlay,
    currency = currency,
    vm = vm,
  )

  valuationSubId?.let { initialId ->
    val invSubs = snapshot.subCategories.filter {
      snapshot.categoryMap[it.categoryId]?.type == CategoryType.INVESTMENT
    }
    UpdateValuationDialog(
      invSubs = invSubs,
      snapshot = snapshot,
      initialSubId = initialId,
      currencySymbol = currency.symbol,
      onDismiss = { valuationSubId = null },
      onSave = { subId, valPaise ->
        vm.saveInvestmentValuation(subId, valPaise)
        valuationSubId = null
      },
    )
  }
}

@Composable
private fun MyAccountsInvestmentTable(
  myAccounts: List<com.example.data.local.AccountEntity>,
  balances: Map<Long, Long>,
  holdingById: Map<Long, InvestmentAccountHolding>,
  portfolioBasisPaise: Long,
  currency: VaultCurrency,
  onOpenAccount: (Long) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
  ) {
    Row(modifier = Modifier.padding(vertical = 4.dp)) {
      InvTableHeaderCell("Account", 122.dp)
      InvTableHeaderCell("Put In", 90.dp, TextAlign.End)
      InvTableHeaderCell("Got Back", 90.dp, TextAlign.End)
      InvTableHeaderCell("Balance", 94.dp, TextAlign.End)
      InvTableHeaderCell("Profit", 90.dp, TextAlign.End)
      InvTableHeaderCell("Holdings", 70.dp, TextAlign.End)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    myAccounts.forEachIndexed { idx, acc ->
      val h = holdingById[acc.id]
      val bal = balances[acc.id] ?: 0L
      val putIn = h?.investedPaise ?: acc.openingBalancePaise.coerceAtLeast(0L)
      val gotBack = h?.withdrawnPaise ?: 0L
      val profitAmt = if (gotBack > putIn) gotBack - putIn else 0L
      val holdingShare = h?.holdingsPct ?: if (portfolioBasisPaise > 0L && acc.kind.isInvestmentAccount()) {
        (bal.coerceAtLeast(0L) * 100.0) / portfolioBasisPaise.toDouble()
      } else {
        0.0
      }
      val sliceColor = ChartSlicePalette[idx % ChartSlicePalette.size]
      Row(
        modifier = Modifier
          .clickable { onOpenAccount(acc.id) }
          .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(modifier = Modifier.width(122.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(sliceColor),
          )
          Spacer(Modifier.width(5.dp))
          Column {
            Text(
              text = "${acc.icon} ${acc.name}",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = acc.kind.label,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
          }
        }
        InvTableValueCell(CurrencyFormatter.formatPaise(putIn, currency, forceDecimals = true), 90.dp, TextAlign.End)
        InvTableValueCell(CurrencyFormatter.formatPaise(gotBack, currency, forceDecimals = true), 90.dp, TextAlign.End)
        InvTableValueCell(
          text = CurrencyFormatter.formatPaise(bal, currency, forceDecimals = true),
          width = 94.dp,
          align = TextAlign.End,
          color = if (bal < 0L) CoralCrimson else MaterialTheme.colorScheme.onSurface,
          bold = true,
        )
        InvTableValueCell(
          text = if (profitAmt > 0L) {
            "+${CurrencyFormatter.formatPaise(profitAmt, currency, forceDecimals = true)}"
          } else if (h?.isLoss == true) {
            CurrencyFormatter.formatPaise(h.pnlPaise, currency, forceDecimals = true)
          } else {
            CurrencyFormatter.formatPaise(0L, currency, forceDecimals = true)
          },
          width = 90.dp,
          align = TextAlign.End,
          color = when {
            profitAmt > 0L -> ElectricMint
            h?.isLoss == true -> CoralCrimson
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          },
          bold = profitAmt > 0L,
        )
        InvTableValueCell(
          text = if (acc.kind.isInvestmentAccount() || holdingShare > 0.0) {
            CurrencyFormatter.formatPercent(holdingShare, decimals = 2)
          } else {
            "—"
          },
          width = 70.dp,
          align = TextAlign.End,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    }
  }
}

@Composable
private fun NonLoanEntityCard(
  summary: EntityInvestmentSummary,
  dueAmountPaise: Long?,
  selectedVisual: MoneyCardVisual?,
  currency: VaultCurrency,
  onToggleVisual: (MoneyCardVisual) -> Unit,
  onOpenAccount: (Long) -> Unit,
  onSettle: (() -> Unit)?,
) {
  val entity = summary.entity
  TrackerCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${entity.icon} ${entity.name}",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = MoneyBrightGreen,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val profitWord = if (summary.profitPaise > 0L) {
          "Profit +${CurrencyFormatter.formatPaise(summary.profitPaise, currency, forceDecimals = true)}"
        } else {
          "Profit ${CurrencyFormatter.formatPaise(0L, currency, forceDecimals = true)}"
        }
        val holdingsWord = "Holdings ${CurrencyFormatter.formatPercent(summary.holdingsPct, decimals = 2)}"
        Text(
          text = "$profitWord · $holdingsWord",
          style = MaterialTheme.typography.labelSmall,
          color = if (summary.profitPaise > 0L) ElectricMint else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MoneyPillButton(
          label = "Chart",
          selected = selectedVisual == MoneyCardVisual.CHART,
          onClick = { onToggleVisual(MoneyCardVisual.CHART) },
          modifier = Modifier.testTag("entity_chart_${entity.id}"),
        )
        MoneyPillButton(
          label = "Table",
          selected = selectedVisual == MoneyCardVisual.TABLE,
          onClick = { onToggleVisual(MoneyCardVisual.TABLE) },
          modifier = Modifier.testTag("entity_table_${entity.id}"),
        )
      }
    }

    if (dueAmountPaise != null && dueAmountPaise != 0L && onSettle != null) {
      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (dueAmountPaise > 0L) {
            "Owes you ${CurrencyFormatter.formatPaise(dueAmountPaise, currency, forceDecimals = true)}"
          } else {
            "You owe ${CurrencyFormatter.formatPaise(abs(dueAmountPaise), currency, forceDecimals = true)}"
          },
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          color = if (dueAmountPaise > 0L) ElectricMint else CoralCrimson,
        )
        OutlinedButton(
          onClick = onSettle,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text("Settle", style = MaterialTheme.typography.labelMedium)
        }
      }
    }

    if (selectedVisual == MoneyCardVisual.CHART) {
      Spacer(Modifier.height(10.dp))
      val slices = buildList {
        summary.accounts.forEachIndexed { idx, acc ->
          val w = if (acc.currentBalancePaise > 0L) acc.currentBalancePaise else acc.investedPaise
          if (w > 0L) {
            add(
              DonutSliceItem(
                name = "${acc.account.icon} ${acc.account.name}",
                valuePaise = w,
                color = ChartSlicePalette[idx % ChartSlicePalette.size],
              ),
            )
          }
        }
        if (isEmpty() && (summary.putInPaise > 0L || summary.gotBackPaise > 0L)) {
          if (summary.putInPaise > 0L) add(DonutSliceItem("Put In", summary.putInPaise, ChartSlicePalette[0]))
          if (summary.gotBackPaise > 0L) add(DonutSliceItem("Got Back", summary.gotBackPaise, ChartSlicePalette[1]))
          if (summary.profitPaise > 0L) add(DonutSliceItem("Profit", summary.profitPaise, ElectricMint))
        }
      }
      CategoryPieWithLegend(
        items = slices,
        currency = currency,
        emptyLabel = "No investment activity for ${entity.name} yet.",
      )
    } else if (selectedVisual == MoneyCardVisual.TABLE) {
      Spacer(Modifier.height(10.dp))
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
      ) {
        Row(modifier = Modifier.padding(vertical = 4.dp)) {
          InvTableHeaderCell("Account / Item", 122.dp)
          InvTableHeaderCell("Put In", 90.dp, TextAlign.End)
          InvTableHeaderCell("Got Back", 90.dp, TextAlign.End)
          InvTableHeaderCell("Profit", 90.dp, TextAlign.End)
          InvTableHeaderCell("Holdings", 70.dp, TextAlign.End)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        if (summary.accounts.isEmpty()) {
          Row(
            modifier = Modifier.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            InvTableValueCell("${entity.icon} ${entity.name}", 122.dp, TextAlign.Start, bold = true)
            InvTableValueCell(CurrencyFormatter.formatPaise(summary.putInPaise, currency, forceDecimals = true), 90.dp, TextAlign.End)
            InvTableValueCell(CurrencyFormatter.formatPaise(summary.gotBackPaise, currency, forceDecimals = true), 90.dp, TextAlign.End)
            InvTableValueCell(
              text = if (summary.profitPaise > 0L) {
                "+${CurrencyFormatter.formatPaise(summary.profitPaise, currency, forceDecimals = true)}"
              } else {
                CurrencyFormatter.formatPaise(0L, currency, forceDecimals = true)
              },
              width = 90.dp,
              align = TextAlign.End,
              color = if (summary.profitPaise > 0L) ElectricMint else MaterialTheme.colorScheme.onSurfaceVariant,
              bold = summary.profitPaise > 0L,
            )
            InvTableValueCell(
              text = CurrencyFormatter.formatPercent(summary.holdingsPct, decimals = 2),
              width = 70.dp,
              align = TextAlign.End,
            )
          }
        } else {
          summary.accounts.forEachIndexed { idx, accH ->
            val profit = if (accH.withdrawnPaise > accH.investedPaise) accH.withdrawnPaise - accH.investedPaise else 0L
            val color = ChartSlicePalette[idx % ChartSlicePalette.size]
            Row(
              modifier = Modifier
                .clickable { onOpenAccount(accH.account.id) }
                .padding(vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(modifier = Modifier.width(122.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
                Spacer(Modifier.width(5.dp))
                Text(
                  text = "${accH.account.icon} ${accH.account.name}",
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              InvTableValueCell(CurrencyFormatter.formatPaise(accH.investedPaise, currency, forceDecimals = true), 90.dp, TextAlign.End)
              InvTableValueCell(CurrencyFormatter.formatPaise(accH.withdrawnPaise, currency, forceDecimals = true), 90.dp, TextAlign.End)
              InvTableValueCell(
                text = if (profit > 0L) {
                  "+${CurrencyFormatter.formatPaise(profit, currency, forceDecimals = true)}"
                } else {
                  CurrencyFormatter.formatPaise(0L, currency, forceDecimals = true)
                },
                width = 90.dp,
                align = TextAlign.End,
                color = if (profit > 0L) ElectricMint else MaterialTheme.colorScheme.onSurfaceVariant,
                bold = profit > 0L,
              )
              InvTableValueCell(
                text = CurrencyFormatter.formatPercent(accH.holdingsPct, decimals = 2),
                width = 70.dp,
                align = TextAlign.End,
              )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
          }
        }
      }
    }
  }
}

@Composable
private fun LoanEntityStatsCard(
  summary: EntityLoanSummary,
  currency: VaultCurrency,
  onOpenAccount: (Long) -> Unit,
  onSettle: (() -> Unit)?,
) {
  val entity = summary.entity
  val net = summary.netOutstandingPaise
  val statusText = when {
    net > 0L -> "Owes You"
    net < 0L -> "You Owe"
    else -> "Settled"
  }
  val statusColor = when {
    net > 0L -> ElectricMint
    net < 0L -> CoralCrimson
    else -> MaterialTheme.colorScheme.onSurfaceVariant
  }
  val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

  TrackerCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${entity.icon} ${entity.name}",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = LoanBlue,
        )
        Text(
          text = "Loan Entity · ${summary.transactionCount} entries" +
            (summary.lastActivityMillis?.let { " · Last ${dateFmt.format(Date(it))}" } ?: ""),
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
          text = statusText,
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = statusColor,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }

    Spacer(Modifier.height(10.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      LoanStatMiniCell(
        label = "Lent / Paid",
        value = CurrencyFormatter.formatPaise(summary.principalLentPaise, currency, forceDecimals = true),
        modifier = Modifier.weight(1f),
      )
      LoanStatMiniCell(
        label = "Borrowed / Got",
        value = CurrencyFormatter.formatPaise(summary.principalBorrowedPaise, currency, forceDecimals = true),
        modifier = Modifier.weight(1f),
      )
      LoanStatMiniCell(
        label = "Net Due",
        value = CurrencyFormatter.formatPaise(abs(net), currency, forceDecimals = true),
        valueColor = statusColor,
        modifier = Modifier.weight(1f),
      )
    }

    if (summary.interestOrExtraPaise > 0L) {
      Spacer(Modifier.height(6.dp))
      Text(
        text = "Interest / Extra beyond principal: ${CurrencyFormatter.formatPaise(summary.interestOrExtraPaise, currency, forceDecimals = true)}",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = InvestmentYellow,
      )
    }

    Spacer(Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Repayment Progress",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = CurrencyFormatter.formatPercent(summary.repaymentProgressPct, decimals = 1),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = LoanBlue,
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
          .fillMaxWidth((summary.repaymentProgressPct / 100.0).toFloat().coerceIn(0f, 1f))
          .fillMaxHeight()
          .clip(RoundedCornerShape(4.dp))
          .background(if (summary.isSettled) ElectricMint else LoanBlue),
      )
    }

    if (summary.loanAccounts.isNotEmpty()) {
      Spacer(Modifier.height(8.dp))
      summary.loanAccounts.forEach { acc ->
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenAccount(acc.id) }
            .padding(vertical = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "${acc.icon} ${acc.name} (${acc.kind.label})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = CurrencyFormatter.formatPaise(summary.loanAccountBalancePaise, currency, forceDecimals = true),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
          )
        }
      }
    }

    if (onSettle != null) {
      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        OutlinedButton(
          onClick = onSettle,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        ) {
          Text("Settle Due", style = MaterialTheme.typography.labelMedium)
        }
      }
    }
  }
}

@Composable
private fun LoanStatMiniCell(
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
private fun MoneyPillButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
    border = BorderStroke(
      width = 1.dp,
      color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
    ),
    modifier = modifier
      .clip(RoundedCornerShape(6.dp))
      .clickable(onClick = onClick),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
  }
}

@Composable
private fun InvTableHeaderCell(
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
private fun InvTableValueCell(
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

@Composable
private fun KeyValRow(
  label: String,
  value: String,
  bold: Boolean = false,
  muted: Boolean = false,
  valueColor: Color? = null,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium,
      color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
    )
    Text(
      text = value,
      style = if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
      color = valueColor ?: if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdateValuationDialog(
  invSubs: List<com.example.data.local.SubCategoryEntity>,
  snapshot: com.example.domain.VaultSnapshot,
  initialSubId: Long,
  currencySymbol: String,
  onDismiss: () -> Unit,
  onSave: (Long, Long) -> Unit,
) {
  var selectedSubId by remember { mutableStateOf(initialSubId) }
  var expanded by remember { mutableStateOf(false) }
  var valueText by remember { mutableStateOf("") }
  val selectedSub = invSubs.firstOrNull { it.id == selectedSubId }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Current market value") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
          OutlinedTextField(
            value = selectedSub?.let { "${snapshot.categoryMap[it.categoryId]?.name ?: ""} › ${it.icon} ${it.name}" } ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text("Investment") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            invSubs.forEach { s ->
              DropdownMenuItem(
                text = { Text("${snapshot.categoryMap[s.categoryId]?.name ?: ""} › ${s.icon} ${s.name}") },
                onClick = {
                  selectedSubId = s.id
                  expanded = false
                },
              )
            }
          }
        }
        OutlinedTextField(
          value = valueText,
          onValueChange = { valueText = it },
          label = { Text("Value today ($currencySymbol)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      val parsed = CurrencyFormatter.parseToPaise(valueText)
      Button(
        onClick = { if (parsed != null && parsed >= 0L) onSave(selectedSubId, parsed) },
        enabled = parsed != null && parsed >= 0L,
      ) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
