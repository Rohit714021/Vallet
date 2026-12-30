package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AccountEntity
import com.example.data.local.AccountKind
import com.example.data.local.CategoryType
import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InvestmentAssetEntity
import com.example.data.local.LoanAccountEntity
import com.example.data.local.LoanDirection
import com.example.data.local.PersonEntity
import com.example.data.local.RecurrenceFrequency
import com.example.data.local.TransactionNature
import com.example.data.local.isInvestmentAccount
import com.example.data.prefs.CurrencyFormatter
import com.example.domain.BudgetAlertLevel
import com.example.domain.BudgetEngine
import com.example.domain.LedgerEngine
import com.example.domain.PortfolioEngine
import com.example.ui.components.BannerTone
import com.example.ui.components.EmojiStrip
import com.example.ui.components.EntryBudgetPanel
import com.example.ui.components.SegmentedOption
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.TrackerBanner
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.WarmAmber
import com.example.ui.viewmodel.TrackerUiState
import com.example.ui.viewmodel.TrackerViewModel
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

private val EntryBrightGreen = Color(0xFF00E676)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEntryScreen(
  state: TrackerUiState,
  vm: TrackerViewModel,
  onNavigateEntries: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val snapshot = state.snapshot
  val draft = state.draft
  val meId = snapshot.selfPerson?.id
  val selectedCat = draft.categoryId?.let { snapshot.categoryMap[it] }
  val selectedSub = draft.subCategoryId?.let { snapshot.subCategoryMap[it] }
  val txType = selectedCat?.type ?: CategoryType.EXPENSE
  val incomingSingle = txType == CategoryType.INCOME ||
    (txType == CategoryType.LOAN && draft.direction == LoanDirection.GET)
  val isDualAccount = txType == CategoryType.TRANSFER || txType == CategoryType.INVESTMENT || draft.selfTransfer

  val visibleAccounts = remember(snapshot.accounts, draft.accountId, draft.toAccountId) {
    snapshot.accounts.filter { !it.archived || it.id == draft.accountId || it.id == draft.toAccountId }
  }
  val sortedInvTargetAccounts = remember(visibleAccounts) {
    visibleAccounts.sortedByDescending { it.kind.isInvestmentAccount() }
  }
  val invHoldings = remember(snapshot) {
    PortfolioEngine.investmentAccountHoldings(snapshot)
  }

  var showDatePicker by remember { mutableStateOf(false) }
  var showTimePicker by remember { mutableStateOf(false) }
  var showOverspendConfirm by remember { mutableStateOf(false) }
  var newEntityCallback by remember { mutableStateOf<((Long) -> Unit)?>(null) }
  var newAccountRequest by remember { mutableStateOf<Pair<Boolean, (Long) -> Unit>?>(null) }
  var showNewAssetDialog by remember { mutableStateOf(false) }
  var showNewLoanDialog by remember { mutableStateOf(false) }
  var showNewPolicyDialog by remember { mutableStateOf(false) }

  val dateTimeFmt = remember { SimpleDateFormat("dd MMM yyyy h:mma", Locale.getDefault()) }
  val budgetWarnings = remember(
    snapshot,
    draft.editingId,
    draft.timestampMillis,
    draft.accountId,
    draft.externalAccountSelected,
    draft.toAccountId,
    draft.subCategoryId,
    draft.direction,
    draft.loanPersonId,
    draft.linkedAssetId,
    draft.linkedLoanId,
    draft.linkedInsuranceId,
    draft.transactionNature,
    draft.amountInput,
    draft.personId,
    draft.splitEnabled,
    draft.shares,
  ) { vm.checkDraftBudgetWarnings() }

  val draftTx = remember(
    snapshot,
    draft.editingId,
    draft.timestampMillis,
    draft.accountId,
    draft.externalAccountSelected,
    draft.toAccountId,
    draft.subCategoryId,
    draft.direction,
    draft.loanPersonId,
    draft.linkedAssetId,
    draft.linkedLoanId,
    draft.linkedInsuranceId,
    draft.transactionNature,
    draft.amountInput,
    draft.personId,
    draft.splitEnabled,
    draft.shares,
  ) { vm.buildTransactionFromDraft() }
  val draftEffect = remember(draftTx, snapshot) {
    if (draftTx != null && LedgerEngine.validate(snapshot, draftTx) == null) {
      LedgerEngine.effect(snapshot, draftTx)
    } else null
  }
  val liveMetrics = remember(snapshot, state.settings, draft.timestampMillis, draft.subCategoryId, draftTx, draft.amountInput, draft.editingId) {
    val entryYm = LedgerEngine.yearMonthOf(draft.timestampMillis)
    val fallbackPaise = CurrencyFormatter.parseToPaise(draft.amountInput) ?: 0L
    BudgetEngine.computeEntryLiveMetrics(
      snapshot = snapshot,
      ym = entryYm,
      selectedSubId = draft.subCategoryId,
      draftTx = draftTx,
      fallbackAmountPaise = fallbackPaise,
      editingTxId = draft.editingId,
      settings = state.settings,
    )
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxSize()) {
      EntryBudgetPanel(
        metrics = liveMetrics,
        currency = state.settings.currency,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outline)

      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (draft.editingId != null) {
          item {
            TrackerBanner(tone = BannerTone.INFO, body = "Editing a saved entry")
          }
        }

        // 1. Centered Date & Time pill box
        item {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable { showDatePicker = true },
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            ) {
              Text(
                text = dateTimeFmt.format(Date(draft.timestampMillis)),
                style = MaterialTheme.typography.titleSmall.copy(
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 15.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
              )
              Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = { showDatePicker = true },
                  modifier = Modifier.size(34.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = "Change date",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                  )
                }
                IconButton(
                  onClick = { showTimePicker = true },
                  modifier = Modifier.size(34.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = "Change time",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }

        if (txType == CategoryType.INVESTMENT) {
          item {
            SegmentedToggle(
              options = listOf(
                SegmentedOption(LoanDirection.GIVE, "Invest money"),
                SegmentedOption(LoanDirection.GET, "Take money out"),
              ),
              selected = draft.direction,
              onSelect = vm::setDirection,
            )
          }
        } else if (txType == CategoryType.LOAN) {
          item {
            SegmentedToggle(
              options = listOf(
                SegmentedOption(LoanDirection.GIVE, "I gave", "lend / pay back"),
                SegmentedOption(LoanDirection.GET, "I got", "borrow / get back"),
              ),
              selected = draft.direction,
              onSelect = vm::setDirection,
            )
          }
        }

        // 2. Self green circle toggle + From + To row
        item {
          val fromList = if (txType == CategoryType.INVESTMENT && draft.direction == LoanDirection.GET) {
            sortedInvTargetAccounts
          } else {
            visibleAccounts
          }
          val toList = if (txType == CategoryType.INVESTMENT && draft.direction == LoanDirection.GIVE) {
            sortedInvTargetAccounts
          } else {
            visibleAccounts
          }
          val extLabel = when (txType) {
            CategoryType.EXPENSE -> "Not my account (entity below paid)"
            CategoryType.LOAN -> "No account involved"
            else -> null
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
          ) {
            // Self circle toggle
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier
                .widthIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { vm.toggleSelfTransfer(!draft.selfTransfer) }
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag("self_transfer_checkbox"),
            ) {
              Text(
                text = "Self",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Box(
                modifier = Modifier
                  .size(44.dp)
                  .clip(CircleShape)
                  .background(
                    if (draft.selfTransfer) EntryBrightGreen else MaterialTheme.colorScheme.surface,
                  )
                  .border(
                    width = if (draft.selfTransfer) 0.dp else 1.5.dp,
                    color = if (draft.selfTransfer) EntryBrightGreen else MaterialTheme.colorScheme.outline,
                    shape = CircleShape,
                  ),
                contentAlignment = Alignment.Center,
              ) {
                if (draft.selfTransfer) {
                  Box(
                    modifier = Modifier
                      .size(16.dp)
                      .clip(CircleShape)
                      .background(EntryBrightGreen),
                  )
                }
              }
            }

            if (isDualAccount) {
              val assetOnlyFromLabel = if (txType == CategoryType.INVESTMENT && draft.direction == LoanDirection.GET && draft.linkedAssetId != null) {
                "From Setup Asset"
              } else null
              val assetOnlyToLabel = if (txType == CategoryType.INVESTMENT && draft.direction == LoanDirection.GIVE && draft.linkedAssetId != null) {
                "Direct to Setup Asset"
              } else null
              AccountDropdownField(
                label = if (txType == CategoryType.INVESTMENT && draft.direction == LoanDirection.GET) {
                  "From SIP / Inv"
                } else {
                  "From"
                },
                accounts = fromList,
                snapshot = snapshot,
                selectedId = draft.accountId,
                isExternal = draft.accountId == null && assetOnlyFromLabel != null,
                externalLabel = assetOnlyFromLabel,
                unselectedLabel = assetOnlyFromLabel ?: "Choose",
                onSelect = { id, ext ->
                  if (assetOnlyFromLabel != null && ext) vm.selectAccount(null, false)
                  else vm.selectAccount(id, ext)
                },
                onNewAccount = {
                  val investOnly = txType == CategoryType.INVESTMENT && draft.direction == LoanDirection.GET
                  newAccountRequest = investOnly to { newId -> vm.selectAccount(newId, false) }
                },
                modifier = Modifier.weight(1f).testTag("entry_from_account"),
              )
              AccountDropdownField(
                label = if (txType == CategoryType.INVESTMENT && draft.direction == LoanDirection.GIVE) {
                  "To SIP / Inv"
                } else {
                  "To"
                },
                accounts = toList,
                snapshot = snapshot,
                selectedId = draft.toAccountId,
                isExternal = draft.toAccountId == null && assetOnlyToLabel != null,
                externalLabel = assetOnlyToLabel,
                unselectedLabel = assetOnlyToLabel ?: "Choose",
                onSelect = { id, _ -> vm.selectToAccount(id) },
                onNewAccount = {
                  val investOnly = txType == CategoryType.INVESTMENT && draft.direction == LoanDirection.GIVE
                  newAccountRequest = investOnly to { newId -> vm.selectToAccount(newId) }
                },
                modifier = Modifier.weight(1f).testTag("entry_to_account"),
              )
            } else {
              AccountDropdownField(
                label = if (incomingSingle) "Received in" else "From",
                accounts = visibleAccounts,
                snapshot = snapshot,
                selectedId = draft.accountId,
                isExternal = draft.externalAccountSelected,
                externalLabel = extLabel,
                onSelect = { id, ext -> vm.selectAccount(id, ext) },
                onNewAccount = {
                  newAccountRequest = false to { newId -> vm.selectAccount(newId, false) }
                },
                modifier = Modifier.weight(1f).testTag("entry_from_account"),
              )
            }
          }
        }

        if (txType == CategoryType.LOAN || selectedSub?.paysLoan == true) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              ConsoleLoanDropdownField(
                loans = snapshot.loanAccounts.filter { !it.isClosed || it.id == draft.linkedLoanId },
                selectedId = draft.linkedLoanId,
                currency = state.settings.currency,
                onSelect = { loanId ->
                  vm.selectLinkedLoan(loanId)
                  val loan = loanId?.let { snapshot.loanAccountMap[it] }
                  if (loan != null && draft.amountInput.isBlank() && loan.emiAmountPaise > 0L) {
                    vm.updateAmountInput(CurrencyFormatter.paiseToInputString(loan.emiAmountPaise))
                  }
                },
                onNewLoan = { showNewLoanDialog = true },
              )
              if (draft.linkedLoanId != null) {
                val nature = draft.transactionNature ?: TransactionNature.EMI_PRINCIPAL
                SegmentedToggle(
                  options = listOf(
                    SegmentedOption(TransactionNature.EMI_PRINCIPAL, "EMI Principal", "reduces debt"),
                    SegmentedOption(TransactionNature.EMI_INTEREST, "EMI Interest", "interest charge"),
                  ),
                  selected = nature,
                  onSelect = vm::setTransactionNature,
                )
                snapshot.loanAccountMap[draft.linkedLoanId]?.let { linkedLoan ->
                  TrackerBanner(
                    tone = BannerTone.INFO,
                    title = "${linkedLoan.loanType.icon} ${linkedLoan.name}",
                    body = "Outstanding ${CurrencyFormatter.formatPaise(linkedLoan.currentOutstandingPaise, state.settings.currency, forceDecimals = true)} · EMI ${CurrencyFormatter.formatPaise(linkedLoan.emiAmountPaise, state.settings.currency, forceDecimals = true)}",
                  )
                }
              }
              EntityDropdownField(
                label = if (txType == CategoryType.LOAN && draft.linkedLoanId == null) {
                  "Loan with (Entity)"
                } else {
                  "Loan entity (optional)"
                },
                entities = snapshot.persons,
                selectedId = draft.loanPersonId,
                blankLabel = "Choose entity or lender",
                onSelect = { vm.selectLoanPerson(it) },
                onNewEntity = { newEntityCallback = { id -> vm.selectLoanPerson(id) } },
              )
            }
          }
        }

        if (txType == CategoryType.INVESTMENT) {
          item {
            @OptIn(ExperimentalLayoutApi::class)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              ConsoleAssetDropdownField(
                assets = snapshot.investmentAssets.filter { it.isActive || it.id == draft.linkedAssetId },
                selectedId = draft.linkedAssetId,
                currency = state.settings.currency,
                onSelect = vm::selectLinkedAsset,
                onNewAsset = { showNewAssetDialog = true },
              )
              if (draft.linkedAssetId != null) {
                val invNatures = listOf(
                  TransactionNature.BUY,
                  TransactionNature.CONTRIBUTION,
                  TransactionNature.SELL,
                  TransactionNature.REDEMPTION,
                  TransactionNature.DIVIDEND,
                  TransactionNature.INTEREST,
                )
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  invNatures.forEach { nature ->
                    FilterChip(
                      selected = draft.transactionNature == nature,
                      onClick = { vm.setTransactionNature(nature) },
                      label = { Text(nature.label) },
                      modifier = Modifier.testTag("entry_nature_${nature.name.lowercase()}"),
                    )
                  }
                }
                snapshot.investmentAssetMap[draft.linkedAssetId]?.let { linkedAsset ->
                  TrackerBanner(
                    tone = BannerTone.INFO,
                    title = "${linkedAsset.sectorType.icon} ${linkedAsset.name}",
                    body = "Current Value ${CurrencyFormatter.formatPaise(linkedAsset.currentValuePaise, state.settings.currency, forceDecimals = true)} · Principal ${CurrencyFormatter.formatPaise(linkedAsset.initialPrincipalPaise, state.settings.currency, forceDecimals = true)}",
                  )
                }
              }
            }
          }
          val targetAccId = if (draft.direction == LoanDirection.GET) draft.accountId else draft.toAccountId
          val holding = targetAccId?.let { id -> invHoldings.firstOrNull { it.account.id == id } }
          if (holding != null) {
            item {
              val enteredPaise = CurrencyFormatter.parseToPaise(draft.amountInput) ?: 0L
              val currency = state.settings.currency
              if (draft.direction == LoanDirection.GET && enteredPaise > 0L && holding.investedPaise > 0L) {
                val projectedOut = holding.withdrawnPaise + (if (draft.editingId != null) 0L else enteredPaise)
                val (pnl, pct, flags) = PortfolioEngine.computeInvestmentReturn(holding.investedPaise, projectedOut)
                if (pct != null) {
                  val pctStr = CurrencyFormatter.formatPercent(pct, decimals = 2, showPlus = true)
                  val tone = when {
                    flags.first -> BannerTone.GOOD
                    flags.second -> BannerTone.BAD
                    else -> BannerTone.INFO
                  }
                  val title = when {
                    flags.first -> "Interest / Profit generated: $pctStr"
                    flags.second -> "Loss of money: $pctStr"
                    else -> "Break-even: 0.00%"
                  }
                  val pnlFormatted = CurrencyFormatter.formatPaise(kotlin.math.abs(pnl), currency, forceDecimals = true)
                  val signWord = if (pnl >= 0L) "+" else "-"
                  TrackerBanner(
                    tone = tone,
                    title = title,
                    body = "Taking out ${CurrencyFormatter.formatPaise(projectedOut, currency, forceDecimals = true)} vs ${CurrencyFormatter.formatPaise(holding.investedPaise, currency, forceDecimals = true)} invested ($signWord$pnlFormatted).",
                  )
                }
              } else {
                TrackerBanner(
                  tone = BannerTone.INFO,
                  title = "${holding.account.icon} ${holding.account.name} (${holding.account.kind.label})",
                  body = "Put in ${CurrencyFormatter.formatPaise(holding.investedPaise, currency, forceDecimals = true)} · Current balance ${CurrencyFormatter.formatPaise(holding.currentBalancePaise, currency, forceDecimals = true)}",
                )
              }
            }
          }
        }

        val isInsuranceContext = txType == CategoryType.INSURANCE ||
          (txType == CategoryType.EXPENSE && (selectedCat?.name?.contains("insur", true) == true || selectedSub?.name?.contains("insur", true) == true))
        if (isInsuranceContext) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              ConsoleInsuranceDropdownField(
                policies = snapshot.insurancePolicies.filter { it.isActive || it.id == draft.linkedInsuranceId },
                selectedId = draft.linkedInsuranceId,
                currency = state.settings.currency,
                onSelect = { policyId ->
                  vm.selectLinkedInsurance(policyId)
                  val policy = policyId?.let { snapshot.insurancePolicyMap[it] }
                  if (policy != null && draft.amountInput.isBlank() && policy.premiumAmountPaise > 0L) {
                    vm.updateAmountInput(CurrencyFormatter.paiseToInputString(policy.premiumAmountPaise))
                  }
                },
                onNewPolicy = { showNewPolicyDialog = true },
              )
              if (draft.linkedInsuranceId != null) {
                snapshot.insurancePolicyMap[draft.linkedInsuranceId]?.let { policy ->
                  val dueFmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                  TrackerBanner(
                    tone = BannerTone.INFO,
                    title = "${policy.insuranceType.icon} ${policy.policyName} (${policy.premiumFrequency.label})",
                    body = "Cover ${CurrencyFormatter.formatPaise(policy.sumAssuredPaise, state.settings.currency, forceDecimals = true)} · Next due ${dueFmt.format(Date(policy.dueDate))} (advances automatically on save)",
                  )
                }
              }
            }
          }
        }

        // 3. Category & Sub category dropdowns
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CategoryDropdownField(
              snapshot = snapshot,
              selectedCategoryId = draft.categoryId,
              onSelect = vm::selectCategory,
              modifier = Modifier.weight(1f),
            )
            SubCategoryDropdownField(
              snapshot = snapshot,
              filterCategoryId = draft.categoryId,
              selectedSubId = draft.subCategoryId,
              onSelect = vm::selectSubCategory,
              modifier = Modifier.weight(1f),
            )
          }
        }

        // 4. Amount
        item {
          FieldLabel("Amount") {
            OutlinedTextField(
              value = draft.amountInput,
              onValueChange = vm::updateAmountInput,
              placeholder = { Text("0", fontSize = 22.sp) },
              prefix = {
                Text(
                  text = "${state.settings.currency.symbol} ",
                  fontSize = 22.sp,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              },
              textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              shape = RoundedCornerShape(10.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
              ),
              modifier = Modifier.fillMaxWidth().testTag("amount_input"),
            )
          }
        }

        if (budgetWarnings.isNotEmpty()) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              budgetWarnings.forEach { w ->
                val isOver = w.level == BudgetAlertLevel.OVER
                val actualTxt = CurrencyFormatter.formatPaise(w.actualPaise, state.settings.currency)
                val budgetTxt = CurrencyFormatter.formatPaise(w.budgetPaise, state.settings.currency)
                TrackerBanner(
                  tone = if (isOver) BannerTone.BAD else BannerTone.WARN,
                  body = "${if (isOver) "⚠ Over budget" else "◔ Near budget"}: ${w.label} will be $actualTxt of $budgetTxt",
                )
              }
            }
          }
        }

        // 5. Description + Emoji strip
        item {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FieldLabel("Description") {
              OutlinedTextField(
                value = draft.note,
                onValueChange = vm::updateNote,
                placeholder = { Text("What was it for?") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                  focusedContainerColor = MaterialTheme.colorScheme.surface,
                  unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier.fillMaxWidth().testTag("note_input"),
              )
            }
            EmojiStrip(
              priorityEmoji = selectedSub?.icon,
              onSelectEmoji = vm::appendEmojiToNote,
            )
          }
        }

        // 6. Transaction By (Entity)
        item {
          EntityDropdownField(
            label = "Transaction By",
            entities = snapshot.persons,
            selectedId = draft.personId,
            blankLabel = null,
            onSelect = { vm.selectPerson(it) },
            onNewEntity = { newEntityCallback = { id -> vm.selectPerson(id) } },
          )
        }

        // 7. Split Expenses & Repeat Automatically circular toggles
        if (txType == CategoryType.EXPENSE) {
          item {
            CircularToggleRow(
              label = "Split Expenses",
              checked = draft.splitEnabled,
              onToggle = { vm.toggleSplit(!draft.splitEnabled) },
              modifier = Modifier.testTag("split_checkbox"),
            )
          }

          if (draft.splitEnabled) {
            item {
              Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(
                  modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outline),
                )
                Spacer(Modifier.width(10.dp))
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  FieldLabel("How many entities (including you, if you share)") {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      OutlinedButton(onClick = { vm.setSplitCount(draft.shares.size - 1) }) { Text("−") }
                      Text(
                        text = draft.shares.size.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 12.dp),
                      )
                      OutlinedButton(onClick = { vm.setSplitCount(draft.shares.size + 1) }) { Text("+") }
                    }
                  }

                  draft.shares.forEachIndexed { idx, share ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      EntityDropdownField(
                        label = null,
                        entities = snapshot.persons,
                        selectedId = share.personId,
                        blankLabel = "Entity ${idx + 1}",
                        onSelect = { vm.updateSplitPerson(idx, it) },
                        onNewEntity = { newEntityCallback = { id -> vm.updateSplitPerson(idx, id) } },
                        modifier = Modifier.weight(1.4f),
                      )
                      OutlinedTextField(
                        value = share.amountInput,
                        onValueChange = { vm.updateSplitAmount(idx, it) },
                        placeholder = { Text("0") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                      )
                    }
                  }

                  TextButton(onClick = vm::splitEqually) {
                    Text("Split equally", color = MaterialTheme.colorScheme.primary)
                  }
                }
              }
            }
          }
        }

        if (draftEffect != null && draftEffect.debts.isNotEmpty()) {
          item {
            val debtLines = draftEffect.debts.joinToString("\n") { d ->
              val a = if (d.debtorId == meId) "You" else snapshot.personMap[d.debtorId]?.name ?: "?"
              val b = if (d.creditorId == meId) "You" else snapshot.personMap[d.creditorId]?.name ?: "?"
              "$a → owes → $b: ${CurrencyFormatter.formatPaise(d.amountPaise, state.settings.currency)}"
            }
            TrackerBanner(
              tone = BannerTone.INFO,
              title = "Balances updated",
              body = "$debtLines\nAn amount that offsets an existing due reduces it.",
            )
          }
        }

        if (draft.editingId == null && txType != CategoryType.LOAN && !draft.splitEnabled) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              CircularToggleRow(
                label = "Repeat Automatically",
                checked = draft.repeatFrequency != null,
                onToggle = {
                  val next = if (draft.repeatFrequency == null) RecurrenceFrequency.MONTHLY else null
                  vm.setRepeatFrequency(next)
                },
                modifier = Modifier.testTag("repeat_checkbox"),
              )
              if (draft.repeatFrequency != null) {
                SegmentedToggle(
                  options = RecurrenceFrequency.entries.map { SegmentedOption(it, it.label) },
                  selected = draft.repeatFrequency,
                  onSelect = vm::setRepeatFrequency,
                )
              }
            }
          }
        }

        // 8. Star button + Bright Green Save Entry button
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (draft.editingId != null) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = { vm.deleteEditingTransaction(onNavigateEntries) },
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralCrimson),
                  modifier = Modifier.weight(1f),
                ) {
                  Text("Delete")
                }
                OutlinedButton(
                  onClick = {
                    vm.resetDraftToFresh()
                    onNavigateEntries()
                  },
                  modifier = Modifier.weight(1f),
                ) {
                  Text("Cancel")
                }
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(48.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .clickable { vm.setImportant(!draft.important) }
                  .testTag("starred_checkbox"),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = if (draft.important) Icons.Filled.Star else Icons.Outlined.StarOutline,
                  contentDescription = if (draft.important) "Starred important" else "Mark important",
                  tint = if (draft.important) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(30.dp),
                )
              }
              Button(
                onClick = {
                  val hasOver = budgetWarnings.any { it.level == BudgetAlertLevel.OVER }
                  if (hasOver) showOverspendConfirm = true
                  else vm.saveDraftTransaction(onNavigateEntries)
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = EntryBrightGreen,
                  contentColor = Color.Black,
                ),
                modifier = Modifier
                  .weight(1f)
                  .height(50.dp)
                  .testTag("save_entry_button"),
              ) {
                Text(
                  text = if (draft.editingId != null) "Update Entry" else "Save Entry",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
              }
            }
          }
        }
      }
    }
  }

  if (showDatePicker) {
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = draft.timestampMillis)
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(onClick = {
          datePickerState.selectedDateMillis?.let { pickedDate ->
            val zone = ZoneId.systemDefault()
            val oldTime = Instant.ofEpochMilli(draft.timestampMillis).atZone(zone).toLocalTime()
            val newDate = Instant.ofEpochMilli(pickedDate).atZone(ZoneId.of("UTC")).toLocalDate()
            val combined = LocalDateTime.of(newDate, oldTime).atZone(zone).toInstant().toEpochMilli()
            vm.updateDraftTimestamp(combined)
          }
          showDatePicker = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  if (showTimePicker) {
    val zone = ZoneId.systemDefault()
    val currentTime = Instant.ofEpochMilli(draft.timestampMillis).atZone(zone).toLocalTime()
    val timeState = rememberTimePickerState(initialHour = currentTime.hour, initialMinute = currentTime.minute)
    AlertDialog(
      onDismissRequest = { showTimePicker = false },
      title = { Text("Select Time") },
      text = { TimePicker(state = timeState) },
      confirmButton = {
        TextButton(onClick = {
          val date = Instant.ofEpochMilli(draft.timestampMillis).atZone(zone).toLocalDate()
          val updated = LocalDateTime.of(date, LocalTime.of(timeState.hour, timeState.minute))
            .atZone(zone).toInstant().toEpochMilli()
          vm.updateDraftTimestamp(updated)
          showTimePicker = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } },
    )
  }

  if (showOverspendConfirm) {
    val overLines = budgetWarnings.filter { it.level == BudgetAlertLevel.OVER }.joinToString("\n") { w ->
      val actualTxt = CurrencyFormatter.formatPaise(w.actualPaise, state.settings.currency)
      val budgetTxt = CurrencyFormatter.formatPaise(w.budgetPaise, state.settings.currency)
      val overTxt = CurrencyFormatter.formatPaise(w.actualPaise - w.budgetPaise, state.settings.currency)
      "${w.label}: $actualTxt of $budgetTxt (over by $overTxt)"
    }
    AlertDialog(
      onDismissRequest = { showOverspendConfirm = false },
      title = { Text("Budget overspent") },
      text = { Text(overLines) },
      confirmButton = {
        Button(onClick = {
          showOverspendConfirm = false
          vm.saveDraftTransaction(onNavigateEntries)
        }) { Text("Save anyway") }
      },
      dismissButton = {
        TextButton(onClick = { showOverspendConfirm = false }) { Text("Cancel") }
      },
    )
  }

  newEntityCallback?.let { onCreated ->
    QuickNewEntityDialog(
      onDismiss = { newEntityCallback = null },
      onSave = { name, isLoan ->
        vm.savePerson(
          PersonEntity(
            name = name,
            icon = if (isLoan) "🤝" else "👤",
            isSelf = false,
            isLoanEntity = isLoan,
          ),
        ) { id ->
          onCreated(id)
        }
        newEntityCallback = null
      },
    )
  }

  newAccountRequest?.let { (investmentOnly, onCreated) ->
    QuickNewAccountDialog(
      investmentOnly = investmentOnly,
      ownerPersonId = meId ?: snapshot.persons.firstOrNull()?.id ?: 1L,
      currencySymbol = state.settings.currency.symbol,
      onDismiss = { newAccountRequest = null },
      onSave = { acc ->
        vm.saveAccount(acc) { id -> onCreated(id) }
        newAccountRequest = null
      },
    )
  }

  if (showNewAssetDialog) {
    InvestmentAssetEditorDialog(
      initial = null,
      currency = state.settings.currency,
      onDismiss = { showNewAssetDialog = false },
      onSave = { asset ->
        vm.saveInvestmentAsset(asset) { newId -> vm.selectLinkedAsset(newId) }
        showNewAssetDialog = false
      },
    )
  }

  if (showNewLoanDialog) {
    LoanAccountEditorDialog(
      initial = null,
      currency = state.settings.currency,
      onDismiss = { showNewLoanDialog = false },
      onSave = { loan ->
        vm.saveLoanAccount(loan) { newId -> vm.selectLinkedLoan(newId) }
        showNewLoanDialog = false
      },
    )
  }

  if (showNewPolicyDialog) {
    InsurancePolicyEditorDialog(
      initial = null,
      currency = state.settings.currency,
      onDismiss = { showNewPolicyDialog = false },
      onSave = { policy ->
        vm.saveInsurancePolicy(policy) { newId -> vm.selectLinkedInsurance(newId) }
        showNewPolicyDialog = false
      },
    )
  }
}

@Composable
private fun CircularToggleRow(
  label: String,
  checked: Boolean,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onToggle)
      .padding(horizontal = 4.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier = Modifier
        .size(22.dp)
        .clip(CircleShape)
        .background(if (checked) EntryBrightGreen else Color.Transparent)
        .border(
          width = 1.5.dp,
          color = if (checked) EntryBrightGreen else MaterialTheme.colorScheme.outline,
          shape = CircleShape,
        ),
      contentAlignment = Alignment.Center,
    ) {
      if (checked) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = null,
          tint = Color.Black,
          modifier = Modifier.size(14.dp),
        )
      }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun FieldLabel(
  label: String,
  content: @Composable () -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(bottom = 4.dp),
    )
    content()
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountDropdownField(
  label: String,
  accounts: List<AccountEntity>,
  snapshot: com.example.domain.VaultSnapshot,
  selectedId: Long?,
  isExternal: Boolean,
  externalLabel: String?,
  onSelect: (Long?, Boolean) -> Unit,
  modifier: Modifier = Modifier,
  unselectedLabel: String = "Choose",
  onNewAccount: (() -> Unit)? = null,
) {
  var expanded by remember { mutableStateOf(false) }
  val meId = snapshot.selfPerson?.id
  val selectedAcc = selectedId?.let { snapshot.accountMap[it] }
  val display = when {
    isExternal && externalLabel != null -> externalLabel
    selectedAcc != null -> {
      val ownerSuffix = if (selectedAcc.ownerPersonId != meId) {
        " (${snapshot.personMap[selectedAcc.ownerPersonId]?.name ?: ""})"
      } else ""
      "${selectedAcc.name}$ownerSuffix"
    }
    else -> unselectedLabel
  }

  Column(modifier = modifier) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(bottom = 4.dp),
    )
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
      OutlinedTextField(
        value = display,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
      )
      ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        if (accounts.isEmpty()) {
          DropdownMenuItem(
            text = { Text("No accounts yet", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            enabled = false,
            onClick = {},
          )
        } else {
          accounts.forEach { acc ->
            val ownerSuffix = if (acc.ownerPersonId != meId) {
              " (${snapshot.personMap[acc.ownerPersonId]?.name ?: ""})"
            } else ""
            val kindSuffix = if (acc.kind.isInvestmentAccount()) " · ${acc.kind.label}" else ""
            DropdownMenuItem(
              text = { Text("${acc.icon} ${acc.name}$ownerSuffix$kindSuffix", maxLines = 1, overflow = TextOverflow.Ellipsis) },
              onClick = {
                onSelect(acc.id, false)
                expanded = false
              },
            )
          }
        }
        if (externalLabel != null) {
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text(externalLabel) },
            onClick = {
              onSelect(null, true)
              expanded = false
            },
          )
        }
        if (onNewAccount != null) {
          HorizontalDivider()
          DropdownMenuItem(
            text = { Text("+ New account", color = MaterialTheme.colorScheme.primary) },
            onClick = {
              expanded = false
              onNewAccount()
            },
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDropdownField(
  snapshot: com.example.domain.VaultSnapshot,
  selectedCategoryId: Long?,
  onSelect: (Long?) -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  val selected = selectedCategoryId?.let { snapshot.categoryMap[it] }
  val display = selected?.name ?: "Any"

  Column(modifier = modifier) {
    Text(
      text = "Category",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(bottom = 4.dp),
    )
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
      OutlinedTextField(
        value = display,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
      )
      ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
          text = { Text("Any") },
          onClick = {
            onSelect(null)
            expanded = false
          },
        )
        listOf(
          CategoryType.EXPENSE,
          CategoryType.INCOME,
          CategoryType.INVESTMENT,
          CategoryType.LOAN,
          CategoryType.INSURANCE,
          CategoryType.TRANSFER,
        ).forEach { type ->
          val cats = snapshot.categories.filter { it.type == type }
          if (cats.isNotEmpty()) {
            DropdownMenuItem(
              text = {
                Text(
                  text = type.label.uppercase(),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              },
              enabled = false,
              onClick = {},
            )
            cats.forEach { cat ->
              DropdownMenuItem(
                text = { Text("${cat.icon} ${cat.name}") },
                onClick = {
                  onSelect(cat.id)
                  expanded = false
                },
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubCategoryDropdownField(
  snapshot: com.example.domain.VaultSnapshot,
  filterCategoryId: Long?,
  selectedSubId: Long?,
  onSelect: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  val selected = selectedSubId?.let { snapshot.subCategoryMap[it] }
  val display = selected?.name ?: "Choose"
  val subs = remember(snapshot.subCategories, filterCategoryId) {
    if (filterCategoryId != null) {
      snapshot.subCategories.filter { it.categoryId == filterCategoryId }
    } else {
      snapshot.subCategories
    }
  }

  Column(modifier = modifier) {
    Text(
      text = "Sub category",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(bottom = 4.dp),
    )
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
      OutlinedTextField(
        value = display,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
      )
      ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        subs.forEach { sub ->
          val parentName = snapshot.categoryMap[sub.categoryId]?.name ?: ""
          val text = if (filterCategoryId == null && parentName.isNotBlank()) {
            "${sub.icon} ${sub.name} ($parentName)"
          } else {
            "${sub.icon} ${sub.name}"
          }
          DropdownMenuItem(
            text = { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            onClick = {
              onSelect(sub.id)
              expanded = false
            },
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntityDropdownField(
  label: String?,
  entities: List<PersonEntity>,
  selectedId: Long?,
  blankLabel: String?,
  onSelect: (Long) -> Unit,
  onNewEntity: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  val selected = selectedId?.let { id -> entities.firstOrNull { it.id == id } }
  val display = selected?.let { "${it.icon} ${it.name}" } ?: (blankLabel ?: "Choose")

  Column(modifier = modifier) {
    if (label != null) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp),
      )
    }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
      OutlinedTextField(
        value = display,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
      )
      ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        entities.forEach { entity ->
          val loanTag = if (entity.isLoanEntity) " · Loan" else ""
          DropdownMenuItem(
            text = { Text("${entity.icon} ${entity.name}$loanTag") },
            onClick = {
              onSelect(entity.id)
              expanded = false
            },
          )
        }
        HorizontalDivider()
        DropdownMenuItem(
          text = { Text("+ New entity", color = MaterialTheme.colorScheme.primary) },
          onClick = {
            expanded = false
            onNewEntity()
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConsoleAssetDropdownField(
  assets: List<InvestmentAssetEntity>,
  selectedId: Long?,
  currency: com.example.data.prefs.VaultCurrency,
  onSelect: (Long?) -> Unit,
  onNewAsset: () -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val selected = selectedId?.let { id -> assets.firstOrNull { it.id == id } }
  val display = selected?.let { "${it.sectorType.icon} ${it.name}" } ?: "None (account-only)"

  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = "Link Setup Investment Asset (optional)",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(bottom = 4.dp),
    )
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
      OutlinedTextField(
        value = display,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth().testTag("entry_link_asset"),
      )
      ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
          text = { Text("None (account-only)") },
          onClick = {
            onSelect(null)
            expanded = false
          },
        )
        assets.forEach { asset ->
          DropdownMenuItem(
            text = {
              Text(
                "${asset.sectorType.icon} ${asset.name} (${CurrencyFormatter.formatPaise(asset.currentValuePaise, currency, forceDecimals = true)})",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            onClick = {
              onSelect(asset.id)
              expanded = false
            },
          )
        }
        HorizontalDivider()
        DropdownMenuItem(
          text = { Text("+ New Investment Asset", color = MaterialTheme.colorScheme.primary) },
          onClick = {
            expanded = false
            onNewAsset()
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConsoleLoanDropdownField(
  loans: List<LoanAccountEntity>,
  selectedId: Long?,
  currency: com.example.data.prefs.VaultCurrency,
  onSelect: (Long?) -> Unit,
  onNewLoan: () -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val selected = selectedId?.let { id -> loans.firstOrNull { it.id == id } }
  val display = selected?.let { "${it.loanType.icon} ${it.name}" } ?: "None (entity loan only)"

  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = "Link Setup Loan Account (optional)",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(bottom = 4.dp),
    )
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
      OutlinedTextField(
        value = display,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth().testTag("entry_link_loan"),
      )
      ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
          text = { Text("None (entity loan only)") },
          onClick = {
            onSelect(null)
            expanded = false
          },
        )
        loans.forEach { loan ->
          DropdownMenuItem(
            text = {
              Text(
                "${loan.loanType.icon} ${loan.name} (Due ${CurrencyFormatter.formatPaise(loan.currentOutstandingPaise, currency, forceDecimals = true)})",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            onClick = {
              onSelect(loan.id)
              expanded = false
            },
          )
        }
        HorizontalDivider()
        DropdownMenuItem(
          text = { Text("+ New Loan Account", color = MaterialTheme.colorScheme.primary) },
          onClick = {
            expanded = false
            onNewLoan()
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConsoleInsuranceDropdownField(
  policies: List<InsurancePolicyEntity>,
  selectedId: Long?,
  currency: com.example.data.prefs.VaultCurrency,
  onSelect: (Long?) -> Unit,
  onNewPolicy: () -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val selected = selectedId?.let { id -> policies.firstOrNull { it.id == id } }
  val display = selected?.let { "${it.insuranceType.icon} ${it.policyName}" } ?: "None"

  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = "Link Insurance Policy (optional)",
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(bottom = 4.dp),
    )
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
      OutlinedTextField(
        value = display,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surface,
          unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth().testTag("entry_link_insurance"),
      )
      ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
          text = { Text("None") },
          onClick = {
            onSelect(null)
            expanded = false
          },
        )
        policies.forEach { policy ->
          DropdownMenuItem(
            text = {
              Text(
                "${policy.insuranceType.icon} ${policy.policyName} (${CurrencyFormatter.formatPaise(policy.premiumAmountPaise, currency, forceDecimals = true)})",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            onClick = {
              onSelect(policy.id)
              expanded = false
            },
          )
        }
        HorizontalDivider()
        DropdownMenuItem(
          text = { Text("+ New Insurance Policy", color = MaterialTheme.colorScheme.primary) },
          onClick = {
            expanded = false
            onNewPolicy()
          },
        )
      }
    }
  }
}

@Composable
private fun QuickNewEntityDialog(
  onDismiss: () -> Unit,
  onSave: (String, Boolean) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var isLoan by remember { mutableStateOf(false) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("New entity") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Entity name") },
          placeholder = { Text("Person, lender, SIP or broker") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth().clickable { isLoan = !isLoan },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = isLoan, onCheckedChange = { isLoan = it })
          Text("Loan entity (track lending / borrowing)", style = MaterialTheme.typography.bodySmall)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { if (name.isNotBlank()) onSave(name.trim(), isLoan) },
        enabled = name.isNotBlank(),
      ) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickNewAccountDialog(
  investmentOnly: Boolean,
  ownerPersonId: Long,
  currencySymbol: String,
  onDismiss: () -> Unit,
  onSave: (AccountEntity) -> Unit,
) {
  val kinds = if (investmentOnly) {
    listOf(
      AccountKind.DEMAT,
      AccountKind.EQUITIES,
      AccountKind.GOVT_DEPOSITS,
      AccountKind.PRIVATE_DEPOSITS,
      AccountKind.REAL_ESTATE,
      AccountKind.COMMODITIES,
    )
  } else {
    AccountKind.entries
  }
  var name by remember { mutableStateOf("") }
  var kind by remember(investmentOnly) { mutableStateOf(if (investmentOnly) AccountKind.EQUITIES else AccountKind.BANK) }
  var openingText by remember { mutableStateOf("0") }
  var kindExpanded by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (investmentOnly) "New investment account" else "New account") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Account name") },
          placeholder = { Text(if (investmentOnly) "e.g. SBI Nifty 50 SIP" else "e.g. HDFC Bank") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        ExposedDropdownMenuBox(expanded = kindExpanded, onExpandedChange = { kindExpanded = !kindExpanded }) {
          OutlinedTextField(
            value = kind.label,
            onValueChange = {},
            readOnly = true,
            label = { Text("Account type") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = kindExpanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = kindExpanded, onDismissRequest = { kindExpanded = false }) {
            kinds.forEach { k ->
              DropdownMenuItem(
                text = { Text(k.label) },
                onClick = {
                  kind = k
                  kindExpanded = false
                },
              )
            }
          }
        }
        OutlinedTextField(
          value = openingText,
          onValueChange = { openingText = it },
          label = { Text("Opening balance ($currencySymbol)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      val openingPaise = CurrencyFormatter.parseToPaise(openingText.ifBlank { "0" }) ?: 0L
      Button(
        onClick = {
          if (name.isNotBlank()) {
            val icon = when (kind) {
              AccountKind.LOAN -> "🤝"
              AccountKind.BANK -> "🏦"
              AccountKind.CREDIT_CARD -> "💳"
              AccountKind.WALLET -> "👛"
              AccountKind.DEMAT, AccountKind.EQUITIES -> "📈"
              AccountKind.GOVT_DEPOSITS, AccountKind.PRIVATE_DEPOSITS -> "🏛️"
              AccountKind.REAL_ESTATE -> "🏠"
              AccountKind.COMMODITIES -> "🪙"
            }
            onSave(
              AccountEntity(
                name = name.trim(),
                icon = icon,
                kind = kind,
                ownerPersonId = ownerPersonId,
                openingBalancePaise = openingPaise,
              ),
            )
          }
        },
        enabled = name.isNotBlank(),
      ) { Text("Create") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
