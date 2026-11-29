package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.CategoryType
import com.example.data.prefs.CurrencyFormatter
import com.example.domain.LedgerEngine
import com.example.domain.PortfolioEngine
import com.example.ui.components.DonutSliceItem
import com.example.ui.components.SegmentedOption
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.TrackerCard
import com.example.ui.components.TrackerDonutChart
import com.example.ui.components.TrackerNetWorthLineChart
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.InvestmentYellow
import com.example.ui.theme.LoanBlue
import com.example.ui.viewmodel.MoneySubTab
import com.example.ui.viewmodel.TrackerUiState
import com.example.ui.viewmodel.TrackerViewModel
import java.text.SimpleDateFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun MoneyScreen(
  state: TrackerUiState,
  vm: TrackerViewModel,
  onOpenAccountEntries: (Long) -> Unit,
  onOpenSettleEntry: (debtorId: Long, creditorId: Long, amountPaise: Long) -> Unit,
  onOpenCalculators: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val snapshot = state.snapshot
  val currency = state.settings.currency
  val meId = snapshot.selfPerson?.id ?: 0L
  val balances = remember(snapshot) { LedgerEngine.balances(snapshot) }
  val dues = remember(snapshot) { LedgerEngine.dues(snapshot) }
  val nw = remember(snapshot) { PortfolioEngine.netWorth(snapshot) }

  var valuationSubId by remember { mutableStateOf<Long?>(null) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 96.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item {
        SegmentedToggle(
          options = MoneySubTab.entries.map { SegmentedOption(it, it.label) },
          selected = state.moneySubTab,
          onSelect = vm::setMoneySubTab,
        )
      }

      when (state.moneySubTab) {
        MoneySubTab.ACCOUNTS -> {
          snapshot.persons.forEach { person ->
            val personAccounts = snapshot.accounts.filter {
              it.ownerPersonId == person.id && (!it.archived || (balances[it.id] ?: 0L) != 0L)
            }
            if (personAccounts.isNotEmpty()) {
              item(key = "acc_grp_${person.id}") {
                val total = personAccounts.sumOf { balances[it.id] ?: 0L }
                TrackerCard {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = if (person.id == meId) "My accounts" else "${person.icon} ${person.name}'s accounts",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                      text = CurrencyFormatter.formatPaise(total, currency),
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                  }
                  Spacer(Modifier.height(6.dp))
                  personAccounts.forEachIndexed { idx, acc ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    val bal = balances[acc.id] ?: 0L
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAccountEntries(acc.id) }
                        .padding(vertical = 10.dp),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column {
                        Text("${acc.icon} ${acc.name}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                        Text(acc.kind.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                      }
                      Text(
                        text = CurrencyFormatter.formatPaise(bal, currency),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (bal < 0L) CoralCrimson else MaterialTheme.colorScheme.onSurface,
                      )
                    }
                  }
                }
              }
            }
          }
          item {
            Text(
              text = "Add accounts and opening balances in Setup.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        MoneySubTab.PEOPLE -> {
          val others = snapshot.persons.filter { it.id != meId }
          item {
            TrackerCard {
              Text("Between you and others", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
              Spacer(Modifier.height(6.dp))
              if (others.isEmpty()) {
                Text(
                  text = "Add people in Setup, or while splitting an expense.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              } else {
                others.forEachIndexed { idx, person ->
                  if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                  val d = dues.firstOrNull {
                    (it.debtorId == person.id && it.creditorId == meId) ||
                      (it.creditorId == person.id && it.debtorId == meId)
                  }
                  val heldInAccounts = snapshot.accounts.filter { it.ownerPersonId == person.id }
                    .sumOf { balances[it.id] ?: 0L }
                  val statusText = when {
                    d == null -> "Settled with you"
                    d.debtorId == person.id -> "owes you"
                    else -> "you owe"
                  } + if (heldInAccounts != 0L) " · their accounts ${CurrencyFormatter.formatPaise(heldInAccounts, currency)}" else ""

                  Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("${person.icon} ${person.name}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                      Text(statusText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                      text = if (d != null) CurrencyFormatter.formatPaise(d.amountPaise, currency) else CurrencyFormatter.formatPaise(0L, currency),
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = when {
                        d == null -> MaterialTheme.colorScheme.onSurface
                        d.debtorId == meId -> CoralCrimson
                        else -> ElectricMint
                      },
                    )
                    if (d != null) {
                      Spacer(Modifier.width(8.dp))
                      OutlinedButton(
                        onClick = { onOpenSettleEntry(d.debtorId, d.creditorId, d.amountPaise) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                      ) {
                        Text("Settle", style = MaterialTheme.typography.labelMedium)
                      }
                    }
                  }
                }
              }
            }
          }

          val betweenOthers = dues.filter { it.debtorId != meId && it.creditorId != meId }
          if (betweenOthers.isNotEmpty()) {
            item {
              TrackerCard {
                Text("Between other people", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(6.dp))
                betweenOthers.forEachIndexed { idx, d ->
                  if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                  val debtorName = snapshot.personMap[d.debtorId]?.name ?: "?"
                  val creditorName = snapshot.personMap[d.creditorId]?.name ?: "?"
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(debtorName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                      Text("owes $creditorName", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                      text = CurrencyFormatter.formatPaise(d.amountPaise, currency),
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                      onClick = { onOpenSettleEntry(d.debtorId, d.creditorId, d.amountPaise) },
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                      Text("Settle", style = MaterialTheme.typography.labelMedium)
                    }
                  }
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
                text = CurrencyFormatter.formatPaise(nw.netWorthPaise, currency),
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
              )
            }
          }

          item {
            TrackerCard {
              KeyValRow("Assets", CurrencyFormatter.formatPaise(nw.assetsPaise, currency), bold = true)
              Spacer(Modifier.height(4.dp))
              KeyValRow("Cash and bank", CurrencyFormatter.formatPaise(nw.cashPaise, currency))
              KeyValRow(
                label = "Investments",
                value = CurrencyFormatter.formatPaise(nw.investmentsPaise, currency),
                valueColor = InvestmentYellow,
              )
              KeyValRow("Owed to you", CurrencyFormatter.formatPaise(nw.receivablePaise, currency))
            }
          }

          item {
            TrackerCard {
              KeyValRow("Liabilities", CurrencyFormatter.formatPaise(nw.liabilitiesPaise, currency), bold = true)
              Spacer(Modifier.height(4.dp))
              KeyValRow("Credit cards / overdraft", CurrencyFormatter.formatPaise(nw.cardAndOverdraftPaise, currency))
              KeyValRow(
                label = "Loans and dues you owe",
                value = CurrencyFormatter.formatPaise(nw.payablePaise, currency),
                valueColor = LoanBlue,
              )
              nw.dues.filter { it.debtorId == meId }.forEach { d ->
                val lender = snapshot.personMap[d.creditorId]?.name ?: "?"
                KeyValRow(
                  label = "   $lender",
                  value = CurrencyFormatter.formatPaise(d.amountPaise, currency),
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
                nw.holdings.forEach { h ->
                  add(DonutSliceItem("${h.sub.icon} ${h.sub.name}", h.currentValuePaise))
                }
              }
              TrackerDonutChart(items = assetSlices, currency = currency)
            }
          }

          item {
            val nowYm = YearMonth.now()
            val months = (5 downTo 0).map { nowYm.minusMonths(it.toLong()) }
            val trend = months.mapIndexed { idx, m ->
              if (idx == 5) nw.netWorthPaise else PortfolioEngine.netWorth(snapshot, LedgerEngine.monthEndMillis(m)).netWorthPaise
            }
            val shortFmt = DateTimeFormatter.ofPattern("MMM", Locale.getDefault())
            TrackerCard {
              Text("Net worth, month by month", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
              Spacer(Modifier.height(8.dp))
              TrackerNetWorthLineChart(
                labels = months.map { it.format(shortFmt) },
                valuesPaise = trend,
                currency = currency,
              )
              Spacer(Modifier.height(4.dp))
              Text(
                text = "Opening balances are counted in every month.",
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
              if (nw.holdings.isEmpty()) {
                Text("No investments recorded.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        text = "Put in ${CurrencyFormatter.formatPaise(h.investedPaise, currency)} · ${if (gain >= 0L) "gain" else "loss"} ${CurrencyFormatter.formatPaise(abs(gain), currency)}",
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
                      text = CurrencyFormatter.formatPaise(h.currentValuePaise, currency),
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
private fun KeyValRow(
  label: String,
  value: String,
  bold: Boolean = false,
  muted: Boolean = false,
  valueColor: androidx.compose.ui.graphics.Color? = null,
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
