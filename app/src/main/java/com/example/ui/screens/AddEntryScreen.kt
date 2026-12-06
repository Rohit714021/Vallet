package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CategoryType
import com.example.data.local.LoanDirection
import com.example.data.local.PersonEntity
import com.example.data.local.RecurrenceFrequency
import com.example.data.prefs.CurrencyFormatter
import com.example.domain.BudgetAlertLevel
import com.example.domain.BudgetEngine
import com.example.domain.LedgerEngine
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
  val incoming = txType == CategoryType.INCOME ||
    ((txType == CategoryType.INVESTMENT || txType == CategoryType.LOAN) && draft.direction == LoanDirection.GET)

  val visibleAccounts = remember(snapshot.accounts, draft.accountId, draft.toAccountId) {
    snapshot.accounts.filter { !it.archived || it.id == draft.accountId || it.id == draft.toAccountId }
  }

  var showDatePicker by remember { mutableStateOf(false) }
  var showTimePicker by remember { mutableStateOf(false) }
  var showOverspendConfirm by remember { mutableStateOf(false) }
  var newPersonCallback by remember { mutableStateOf<((Long) -> Unit)?>(null) }

  val dateTimeFmt = remember { SimpleDateFormat("dd/MM/yyyy, hh:mm a", Locale.getDefault()) }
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
      // Live Monthly Budget, Per Day, Sub-category & HDFC Fund / Card / EMI / Save HUD
      EntryBudgetPanel(
        metrics = liveMetrics,
        currency = state.settings.currency,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outline)

      // Log Entry Form
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(14.dp, 10.dp, 14.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (draft.editingId != null) {
          item {
            TrackerBanner(tone = BannerTone.INFO, body = "Editing a saved entry")
          }
        }

      // 1. Date & Time (current date by default)
      item {
        FieldLabel("Date") {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(MaterialTheme.colorScheme.surface)
              .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
              .clickable { showDatePicker = true }
              .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = dateTimeFmt.format(Date(draft.timestampMillis)),
              style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Icon(
                imageVector = Icons.Default.CalendarMonth,
                contentDescription = "Change date",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { showDatePicker = true },
              )
              Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = "Change time",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { showTimePicker = true },
              )
            }
          }
        }
      }

      // 2. Self + Starred toggles side-by-side
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable { vm.toggleSelfTransfer(!draft.selfTransfer) }
              .padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = draft.selfTransfer,
              onCheckedChange = vm::toggleSelfTransfer,
              modifier = Modifier.testTag("self_transfer_checkbox"),
            )
            Text("Self", style = MaterialTheme.typography.bodyMedium)
          }

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (draft.important) WarmAmber.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
              1.dp,
              if (draft.important) WarmAmber else MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable { vm.setImportant(!draft.important) }
              .testTag("starred_checkbox"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = if (draft.important) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = if (draft.important) "Starred" else "Not starred",
                tint = if (draft.important) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = "Starred",
                style = MaterialTheme.typography.bodyMedium.copy(
                  fontWeight = if (draft.important) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (draft.important) WarmAmber else MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }

      if (txType == CategoryType.TRANSFER) {
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccountDropdownField(
              label = "From account",
              accounts = visibleAccounts,
              snapshot = snapshot,
              selectedId = draft.accountId,
              isExternal = false,
              externalLabel = null,
              onSelect = { id, ext -> vm.selectAccount(id, ext) },
              modifier = Modifier.weight(1f),
            )
            AccountDropdownField(
              label = "To account",
              accounts = visibleAccounts,
              snapshot = snapshot,
              selectedId = draft.toAccountId,
              isExternal = false,
              externalLabel = null,
              onSelect = { id, _ -> vm.selectToAccount(id) },
              modifier = Modifier.weight(1f),
            )
          }
        }
      } else {
        if (txType == CategoryType.INVESTMENT || txType == CategoryType.LOAN) {
          item {
            val opts = if (txType == CategoryType.INVESTMENT) {
              listOf(
                SegmentedOption(LoanDirection.GIVE, "Invest money"),
                SegmentedOption(LoanDirection.GET, "Take money out"),
              )
            } else {
              listOf(
                SegmentedOption(LoanDirection.GIVE, "I gave", "lend / pay back"),
                SegmentedOption(LoanDirection.GET, "I got", "borrow / get back"),
              )
            }
            SegmentedToggle(
              options = opts,
              selected = draft.direction,
              onSelect = vm::setDirection,
            )
          }
        }

        item {
          val extLabel = when (txType) {
            CategoryType.EXPENSE -> "Not my account (person below paid)"
            CategoryType.LOAN -> "No account involved"
            else -> null
          }
          AccountDropdownField(
            label = if (incoming) "Received in" else "Paid from",
            accounts = visibleAccounts,
            snapshot = snapshot,
            selectedId = draft.accountId,
            isExternal = draft.externalAccountSelected,
            externalLabel = extLabel,
            onSelect = { id, ext -> vm.selectAccount(id, ext) },
          )
        }

        if (txType == CategoryType.LOAN || selectedSub?.paysLoan == true) {
          item {
            PersonDropdownField(
              label = if (txType == CategoryType.LOAN) "Loan with" else "Which loan does this pay down? (optional)",
              persons = snapshot.persons,
              selectedId = draft.loanPersonId,
              blankLabel = "Choose person or lender",
              onSelect = { vm.selectLoanPerson(it) },
              onNewPerson = { newPersonCallback = { id -> vm.selectLoanPerson(id) } },
            )
          }
        }
      }

      // 3. Category & Sub category dropdowns (choosing sub-category auto-fills main category!)
      item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

      // 5. Amount (Indian Rupee by default)
      item {
        FieldLabel("Amount") {
          OutlinedTextField(
            value = draft.amountInput,
            onValueChange = vm::updateAmountInput,
            placeholder = { Text("0", fontSize = 24.sp) },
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

      // Budget warnings right below Amount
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

      // 6. Description + Emoji strip
      item {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          FieldLabel("Description") {
            OutlinedTextField(
              value = draft.note,
              onValueChange = vm::updateNote,
              placeholder = { Text("What was it for? 🙂") },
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

      // 7. Person doing this transaction
      item {
        PersonDropdownField(
          label = "Person doing this transaction",
          persons = snapshot.persons,
          selectedId = draft.personId,
          blankLabel = null,
          onSelect = { vm.selectPerson(it) },
          onNewPerson = { newPersonCallback = { id -> vm.selectPerson(id) } },
        )
      }

      // 8. Split this expense
      if (txType == CategoryType.EXPENSE) {
        item {
          Row(
            modifier = Modifier.fillMaxWidth().clickable { vm.toggleSplit(!draft.splitEnabled) },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = draft.splitEnabled,
              onCheckedChange = vm::toggleSplit,
              modifier = Modifier.testTag("split_checkbox"),
            )
            Text("Split this expense", style = MaterialTheme.typography.bodyMedium)
          }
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
                FieldLabel("How many people (including you, if you share)") {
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
                    PersonDropdownField(
                      label = null,
                      persons = snapshot.persons,
                      selectedId = share.personId,
                      blankLabel = "Person ${idx + 1}",
                      onSelect = { vm.updateSplitPerson(idx, it) },
                      onNewPerson = { newPersonCallback = { id -> vm.updateSplitPerson(idx, id) } },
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

      // Live who-owes-whom preview
      if (draftEffect != null && draftEffect.debts.isNotEmpty()) {
        item {
          val debtLines = draftEffect.debts.joinToString("\n") { d ->
            val a = if (d.debtorId == meId) "You" else snapshot.personMap[d.debtorId]?.name ?: "?"
            val b = if (d.creditorId == meId) "You" else snapshot.personMap[d.creditorId]?.name ?: "?"
            "$a → owes → $b: ${CurrencyFormatter.formatPaise(d.amountPaise, state.settings.currency)}"
          }
          TrackerBanner(
            tone = BannerTone.INFO,
            title = "Who owes whom changes",
            body = "$debtLines\nAn amount that offsets an existing due reduces it.",
          )
        }
      }

      // Optional Recurring Schedule on new fixed entries (Expense, Income, Investment, Transfer)
      if (draft.editingId == null && txType != CategoryType.LOAN && !draft.splitEnabled) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  val next = if (draft.repeatFrequency == null) RecurrenceFrequency.MONTHLY else null
                  vm.setRepeatFrequency(next)
                },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = draft.repeatFrequency != null,
                onCheckedChange = { checked ->
                  vm.setRepeatFrequency(if (checked) RecurrenceFrequency.MONTHLY else null)
                },
                modifier = Modifier.testTag("repeat_checkbox"),
              )
              Text("Repeat automatically", style = MaterialTheme.typography.bodyMedium)
            }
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

      // Save / Update / Delete / Cancel buttons
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (draft.editingId != null) {
            OutlinedButton(
              onClick = { vm.deleteEditingTransaction(onNavigateEntries) },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralCrimson),
            ) {
              Text("Delete")
            }
            OutlinedButton(
              onClick = {
                vm.resetDraftToFresh()
                onNavigateEntries()
              },
            ) {
              Text("Cancel")
            }
          }
          Button(
            onClick = {
              val hasOver = budgetWarnings.any { it.level == BudgetAlertLevel.OVER }
              if (hasOver) showOverspendConfirm = true
              else vm.saveDraftTransaction(onNavigateEntries)
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f).height(50.dp).testTag("save_entry_button"),
          ) {
            Text(
              text = if (draft.editingId != null) "Update" else "Save entry",
              style = MaterialTheme.typography.titleMedium,
            )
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

  newPersonCallback?.let { onCreated ->
    QuickNewPersonDialog(
      onDismiss = { newPersonCallback = null },
      onSave = { name ->
        vm.savePerson(PersonEntity(name = name, icon = "👤", isSelf = false)) { id ->
          onCreated(id)
        }
        newPersonCallback = null
      },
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
  accounts: List<com.example.data.local.AccountEntity>,
  snapshot: com.example.domain.VaultSnapshot,
  selectedId: Long?,
  isExternal: Boolean,
  externalLabel: String?,
  onSelect: (Long?, Boolean) -> Unit,
  modifier: Modifier = Modifier,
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
      "${selectedAcc.icon} ${selectedAcc.name}$ownerSuffix"
    }
    else -> "Choose account"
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
        accounts.forEach { acc ->
          val ownerSuffix = if (acc.ownerPersonId != meId) {
            " (${snapshot.personMap[acc.ownerPersonId]?.name ?: ""})"
          } else ""
          DropdownMenuItem(
            text = { Text("${acc.icon} ${acc.name}$ownerSuffix", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            onClick = {
              onSelect(acc.id, false)
              expanded = false
            },
          )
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
  val display = selected?.let { "${it.icon} ${it.name}" } ?: "Any"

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
  val display = selected?.let { "${it.icon} ${it.name}" } ?: "Choose"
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
private fun PersonDropdownField(
  label: String?,
  persons: List<PersonEntity>,
  selectedId: Long?,
  blankLabel: String?,
  onSelect: (Long) -> Unit,
  onNewPerson: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  val selected = selectedId?.let { id -> persons.firstOrNull { it.id == id } }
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
        persons.forEach { person ->
          DropdownMenuItem(
            text = { Text("${person.icon} ${person.name}") },
            onClick = {
              onSelect(person.id)
              expanded = false
            },
          )
        }
        HorizontalDivider()
        DropdownMenuItem(
          text = { Text("+ New person", color = MaterialTheme.colorScheme.primary) },
          onClick = {
            expanded = false
            onNewPerson()
          },
        )
      }
    }
  }
}

@Composable
private fun QuickNewPersonDialog(
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("New person") },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      Button(
        onClick = { if (name.isNotBlank()) onSave(name.trim()) },
        enabled = name.isNotBlank(),
      ) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
