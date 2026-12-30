package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryType
import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InvestmentAssetEntity
import com.example.data.local.LoanAccountEntity
import com.example.data.local.LoanDirection
import com.example.data.local.PersonEntity
import com.example.data.local.RecurrenceFrequency
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.SplitCodec
import com.example.data.local.SubCategoryEntity
import com.example.data.local.TransactionEntity
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.domain.BudgetEngine
import com.example.domain.BulkEntryGenerator
import com.example.domain.LedgerEngine
import com.example.ui.components.BannerTone
import com.example.ui.components.SegmentedOption
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.TrackerBanner
import com.example.ui.components.TrackerCard
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.CyanMist
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.InvestmentYellow
import com.example.ui.theme.LoanBlue
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.categoryTypeColor
import com.example.ui.viewmodel.TrackerUiState
import com.example.ui.viewmodel.TrackerViewModel
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(
  state: TrackerUiState,
  vm: TrackerViewModel,
  onLaunchDocumentPicker: (Intent, (Uri?) -> Unit) -> Unit,
  onOpenCalculators: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val snapshot = state.snapshot
  val settings = state.settings
  val currency = settings.currency
  val meId = snapshot.selfPerson?.id ?: 0L

  var openPanels by remember { mutableStateOf(emptySet<String>()) }
  var openCategoryIds by remember { mutableStateOf(setOf<Long>()) }

  var editAccount by remember { mutableStateOf<AccountEntity?>(null) }
  var addingAccount by remember { mutableStateOf(false) }

  var editPerson by remember { mutableStateOf<PersonEntity?>(null) }
  var addingPerson by remember { mutableStateOf(false) }

  var editCategory by remember { mutableStateOf<CategoryEntity?>(null) }
  var addingCategory by remember { mutableStateOf(false) }

  var editSubPair by remember { mutableStateOf<Pair<CategoryEntity, SubCategoryEntity?>?>(null) }

  var editRecurringRule by remember { mutableStateOf<RecurringRuleEntity?>(null) }
  var addingRecurringRule by remember { mutableStateOf(false) }

  var editAsset by remember { mutableStateOf<InvestmentAssetEntity?>(null) }
  var addingAsset by remember { mutableStateOf(false) }

  var editLoanAccount by remember { mutableStateOf<LoanAccountEntity?>(null) }
  var addingLoanAccount by remember { mutableStateOf(false) }

  var editPolicy by remember { mutableStateOf<InsurancePolicyEntity?>(null) }
  var addingPolicy by remember { mutableStateOf(false) }

  var showTargetsDialog by remember { mutableStateOf(false) }
  var showPinDialog by remember { mutableStateOf(false) }
  var showEraseEntriesConfirm by remember { mutableStateOf(false) }
  var showCsvExportDialog by remember { mutableStateOf(false) }

  val context = LocalContext.current

  var pendingBackupMode by remember { mutableStateOf<BackupMode?>(null) }
  var showBackupModeDialog by remember { mutableStateOf(false) }
  var showBackupPassDialog by remember { mutableStateOf(false) }
  var showRestorePassDialog by remember { mutableStateOf(false) }

  fun takePersistableBackupPermission(uri: Uri) {
    runCatching {
      context.contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
      )
    }
  }

  fun launchCreateBackup(pass: String, fileName: String) {
    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = "application/octet-stream"
      putExtra(Intent.EXTRA_TITLE, fileName)
      addFlags(
        Intent.FLAG_GRANT_READ_URI_PERMISSION or
          Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
          Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
      )
    }
    onLaunchDocumentPicker(intent) { uri ->
      if (uri != null) {
        takePersistableBackupPermission(uri)
        vm.exportEncryptedBackup(uri, pass)
      }
    }
  }

  fun launchUpdateExistingBackup(pass: String) {
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = "*/*"
      putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/octet-stream", "*/*"))
      addFlags(
        Intent.FLAG_GRANT_READ_URI_PERMISSION or
          Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
          Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
      )
    }
    onLaunchDocumentPicker(intent) { uri ->
      if (uri != null) {
        takePersistableBackupPermission(uri)
        vm.exportEncryptedBackup(uri, pass)
      }
    }
  }

  fun launchOpenRestore(pass: String) {
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = "*/*"
    }
    onLaunchDocumentPicker(intent) { uri ->
      if (uri != null) vm.restoreEncryptedBackup(uri, pass)
    }
  }

  fun launchExportCsv(fileName: String, fromMillis: Long?, toMillis: Long?) {
    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = "text/csv"
      putExtra(Intent.EXTRA_TITLE, fileName)
    }
    onLaunchDocumentPicker(intent) { uri ->
      if (uri != null) vm.exportCsv(uri, fromMillis, toMillis)
    }
  }

  fun launchImportCsv() {
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = "*/*"
      putExtra(
        Intent.EXTRA_MIME_TYPES,
        arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain", "*/*"),
      )
    }
    onLaunchDocumentPicker(intent) { uri ->
      if (uri != null) vm.previewCsvImport(uri)
    }
  }

  fun launchDownloadSetupConfig() {
    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = "application/json"
      putExtra(Intent.EXTRA_TITLE, "tracker-setup-$stamp.json")
    }
    onLaunchDocumentPicker(intent) { uri ->
      if (uri != null) vm.exportSetupConfig(uri)
    }
  }

  fun launchUploadSetupConfig() {
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = "*/*"
      putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "*/*"))
    }
    onLaunchDocumentPicker(intent) { uri ->
      if (uri != null) vm.importSetupConfig(uri)
    }
  }

  val currentYm = remember { YearMonth.now() }
  val plannedBudgetPaise = remember(snapshot, currentYm) {
    BudgetEngine.plannedMonthBudgetPaise(snapshot, currentYm)
  }
  val orderedCategories = remember(snapshot.categories) {
    snapshot.categories.sortedBy { it.sortOrder }
  }
  val allocCategories = remember(orderedCategories) {
    orderedCategories.filter {
      it.type == CategoryType.EXPENSE ||
        it.type == CategoryType.INVESTMENT ||
        it.type == CategoryType.LOAN ||
        it.type == CategoryType.INSURANCE
    }
  }
  val incomeCategories = remember(orderedCategories) {
    orderedCategories.filter { it.type == CategoryType.INCOME }
  }
  val subsByCat = remember(snapshot.subCategories) {
    snapshot.subCategories.groupBy { it.categoryId }
  }
  val totalAllocatedPaise = remember(allocCategories, subsByCat, plannedBudgetPaise) {
    allocCategories.sumOf { cat ->
      val subSum = (subsByCat[cat.id] ?: emptyList()).sumOf { it.monthlyBudgetPaise }
      BudgetEngine.resolveCategoryBudgetPaise(cat, subSum, plannedBudgetPaise, 1)
    }
  }
  val totalExpectedIncomePaise = remember(incomeCategories, subsByCat) {
    incomeCategories.sumOf { cat ->
      val subSum = (subsByCat[cat.id] ?: emptyList()).sumOf { it.monthlyBudgetPaise }
      BudgetEngine.resolveCategoryBudgetPaise(cat, subSum, 0L, 1)
    }
  }

  fun togglePanel(key: String) {
    openPanels = if (openPanels.contains(key)) openPanels - key else openPanels + key
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 96.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Section 1: Category Budget Allocations & Expected Income
      item {
        AccordionCard(
          title = "Budget allocations & expected income",
          expanded = openPanels.contains("alloc"),
          onToggle = { togglePanel("alloc") },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Current month 'Budget' base: ${CurrencyFormatter.formatPaise(plannedBudgetPaise, currency)}",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
              color = if (plannedBudgetPaise > 0L) ElectricMint else WarmAmber,
              modifier = Modifier.weight(1f),
            )
            TextButton(
              onClick = { vm.clearBudgetAllocations() },
              modifier = Modifier.testTag("clear_budget_allocations_button"),
            ) {
              Text("Clear", color = CoralCrimson)
            }
          }
          Spacer(Modifier.height(2.dp))
          Text(
            text = "Allocate per category by % of current month Budget or direct amount (defaults to 0 when unset).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))

          if (totalAllocatedPaise > plannedBudgetPaise && totalAllocatedPaise > 0L) {
            val overBy = totalAllocatedPaise - plannedBudgetPaise
            TrackerBanner(
              tone = if (plannedBudgetPaise == 0L) BannerTone.WARN else BannerTone.BAD,
              title = if (plannedBudgetPaise == 0L) "No Budget entry this month" else "Over-allocating budget",
              body = if (plannedBudgetPaise == 0L) {
                "Allocated ${CurrencyFormatter.formatPaise(totalAllocatedPaise, currency)} across categories, but no 'Budget' sub-category transaction exists this month yet."
              } else {
                "Allocated ${CurrencyFormatter.formatPaise(totalAllocatedPaise, currency)} exceeds this month's Budget by ${CurrencyFormatter.formatPaise(overBy, currency)}."
              },
              modifier = Modifier.testTag("over_allocation_warning_banner"),
            )
            Spacer(Modifier.height(8.dp))
          } else if (plannedBudgetPaise > 0L && totalAllocatedPaise > 0L) {
            val unallocated = plannedBudgetPaise - totalAllocatedPaise
            Text(
              text = "Allocated: ${CurrencyFormatter.formatPaise(totalAllocatedPaise, currency)} · Remaining unallocated: ${CurrencyFormatter.formatPaise(unallocated, currency)}",
              style = MaterialTheme.typography.labelSmall,
              color = ElectricMint,
            )
            Spacer(Modifier.height(6.dp))
          }

          if (allocCategories.isEmpty()) {
            Text("No expense/investment/loan categories yet.", style = MaterialTheme.typography.bodySmall)
          } else {
            allocCategories.forEachIndexed { idx, cat ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
              val subSum = (subsByCat[cat.id] ?: emptyList()).sumOf { it.monthlyBudgetPaise }
              CategoryAllocationRow(
                category = cat,
                subSumPaise = subSum,
                plannedBudgetPaise = plannedBudgetPaise,
                currency = currency,
                onSave = { usesPercent, pct, amtPaise ->
                  vm.saveCategoryAllocation(cat, usesPercent, pct, amtPaise)
                },
              )
            }
          }

          Spacer(Modifier.height(12.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          Spacer(Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Expected income by category",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              )
              Text(
                text = "Total expected: ${CurrencyFormatter.formatPaise(totalExpectedIncomePaise, currency)}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = IncomeGreen,
              )
            }
            TextButton(
              onClick = { vm.clearExpectedIncomes() },
              modifier = Modifier.testTag("clear_expected_income_button"),
            ) {
              Text("Clear", color = CoralCrimson)
            }
          }
          Spacer(Modifier.height(6.dp))

          if (incomeCategories.isEmpty()) {
            Text("No income categories yet.", style = MaterialTheme.typography.bodySmall)
          } else {
            incomeCategories.forEachIndexed { idx, cat ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
              val subSum = (subsByCat[cat.id] ?: emptyList()).sumOf { it.monthlyBudgetPaise }
              ExpectedIncomeRow(
                category = cat,
                subSumPaise = subSum,
                currency = currency,
                onSave = { expectedPaise -> vm.saveCategoryExpectedIncome(cat, expectedPaise) },
              )
            }
          }
        }
      }

      // Section 2: Recurring Setup
      item {
        val activeCount = snapshot.recurringRules.count { it.isActive }
        val nextFmt = remember { SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault()) }
        AccordionCard(
          title = "Recurring setup ($activeCount active)",
          expanded = openPanels.contains("rec"),
          onToggle = { togglePanel("rec") },
        ) {
          Text(
            text = "Configure an auto-log or reminder notification on Daily, Monthly, Quarterly, or Yearly schedules (with optional end date). Tap any rule to edit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))

          if (snapshot.recurringRules.isEmpty()) {
            Text(
              text = "No recurring rules yet. Add fixed bills, subscriptions, SIPs, or salary below.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            snapshot.recurringRules.forEachIndexed { idx, rule ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
              val sub = snapshot.subCategoryMap[rule.subCategoryId]
              val cat = sub?.let { snapshot.categoryMap[it.categoryId] }
              val acc = (rule.fromAccountId ?: rule.toAccountId)?.let { snapshot.accountMap[it] }
              val sign = if (cat?.type == CategoryType.INCOME) "+" else "−"
              val amtColor = categoryTypeColor(cat?.type) ?: MaterialTheme.colorScheme.onSurface
              val modeLabel = if (rule.isReminderOnly) "Reminder" else "Auto-log"
              val endLabel = rule.endTimestamp?.let { " · Until ${nextFmt.format(Date(it))}" } ?: ""
              val statusNote = if (rule.isActive) {
                "$modeLabel · Next: ${nextFmt.format(Date(rule.nextDueTimestamp))}$endLabel"
              } else {
                "$modeLabel · Paused$endLabel"
              }
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { editRecurringRule = rule }
                  .padding(vertical = 8.dp)
                  .testTag("recurring_rule_row_${rule.id}"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "${sub?.icon ?: cat?.icon ?: "↻"} ${rule.title} · ${rule.frequency.label}",
                      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                      text = "${cat?.name ?: ""} › ${sub?.name ?: ""} · ${acc?.name ?: ""}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = statusNote,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Column(horizontalAlignment = Alignment.End) {
                    Text(
                      text = "$sign${CurrencyFormatter.formatPaise(rule.amountPaise, currency)}",
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = amtColor,
                    )
                    Switch(
                      checked = rule.isActive,
                      onCheckedChange = { checked -> vm.toggleRecurringRuleActive(rule, checked) },
                    )
                  }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  TextButton(onClick = { vm.runRecurringRuleNow(rule) }) {
                    Text(if (rule.isReminderOnly) "Remind now" else "Log now")
                  }
                }
              }
            }
          }

          Spacer(Modifier.height(8.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { addingRecurringRule = true },
              modifier = Modifier.testTag("add_recurring_rule_button"),
            ) { Text("+ Recurring rule") }
            if (activeCount > 0) {
              OutlinedButton(onClick = { vm.processDueRecurringRules(silentIfZero = false) }) {
                Text("Check due now")
              }
            }
          }
        }
      }

      // Independent Bulk Update section: auto-logs a single entry across any past or future date & time range
      item {
        AccordionCard(
          title = "Bulk update · Auto-log repeated entries",
          expanded = openPanels.contains("bulk"),
          onToggle = { togglePanel("bulk") },
        ) {
          BulkEntryGeneratorContent(
            snapshot = snapshot,
            currency = currency,
            onGenerate = { fromMillis, toMillis, freq, template ->
              vm.generateBulkEntries(fromMillis, toMillis, freq, template)
            },
          )
        }
      }

      // Section 3: Accounts, People, Categories & Sub-Categories (tap to edit, hold [=] drag-and-drop to reorder)
      item {
        AccordionCard(
          title = "Accounts & Banks",
          expanded = openPanels.contains("acc"),
          onToggle = { togglePanel("acc") },
        ) {
          Text(
            text = "Includes Loan, Bank, Credit card, Wallet, Demat, Equities, Govt Deposits, Private Deposits, Real Estate, and Commodities. Tap any account to edit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(6.dp))
          if (snapshot.accounts.isEmpty()) {
            Text(
              text = "No accounts added yet. Tap + Account to add one.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            snapshot.accounts.forEachIndexed { idx, acc ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
              val ownerName = snapshot.personMap[acc.ownerPersonId]?.name ?: "Me"
              val title = "${acc.icon} ${acc.name}" + if (acc.archived) " (hidden)" else ""
              val sub = "${acc.kind.label} · $ownerName · opening ${CurrencyFormatter.formatPaise(acc.openingBalancePaise, currency)}"
              SetupClickableRow(
                title = title,
                subtitle = sub,
                onClick = { editAccount = acc },
                modifier = Modifier.testTag("setup_account_${acc.id}"),
              )
            }
          }
          Spacer(Modifier.height(8.dp))
          OutlinedButton(
            onClick = { addingAccount = true },
            modifier = Modifier.testTag("add_account_button"),
          ) { Text("+ Account") }
        }
      }

      item {
        val totalConsoleCount = snapshot.investmentAssets.size + snapshot.loanAccounts.size + snapshot.insurancePolicies.size
        AccordionCard(
          title = "Assets, loans & insurance ($totalConsoleCount)",
          expanded = openPanels.contains("console"),
          onToggle = { togglePanel("console") },
        ) {
          Text(
            text = "Set up long-term Investment Assets, Loan Accounts, and Insurance Policies for the Asset, Debt & Insurance Console and entry linking.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(10.dp))

          // Investment Assets
          Text(
            text = "Investment Assets (${snapshot.investmentAssets.size})",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = InvestmentYellow,
          )
          if (snapshot.investmentAssets.isEmpty()) {
            Text(
              text = "No investment assets added yet.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = 4.dp),
            )
          } else {
            snapshot.investmentAssets.forEachIndexed { idx, asset ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
              val status = if (asset.isActive) "" else " (inactive)"
              SetupClickableRow(
                title = "${asset.sectorType.icon} ${asset.name}$status",
                subtitle = "${asset.sectorType.label} · ${asset.subType} · Value ${CurrencyFormatter.formatPaise(asset.currentValuePaise, currency, forceDecimals = true)}",
                onClick = { editAsset = asset },
                modifier = Modifier.testTag("setup_asset_${asset.id}"),
              )
            }
          }
          OutlinedButton(
            onClick = { addingAsset = true },
            modifier = Modifier.padding(top = 4.dp).testTag("add_asset_button"),
          ) { Text("+ Asset") }

          Spacer(Modifier.height(12.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          Spacer(Modifier.height(10.dp))

          // Loan Accounts
          Text(
            text = "Loan Accounts (${snapshot.loanAccounts.size})",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = LoanBlue,
          )
          if (snapshot.loanAccounts.isEmpty()) {
            Text(
              text = "No loan accounts added yet.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = 4.dp),
            )
          } else {
            snapshot.loanAccounts.forEachIndexed { idx, loan ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
              val closedSuffix = if (loan.isClosed) " (closed)" else ""
              SetupClickableRow(
                title = "${loan.loanType.icon} ${loan.name}$closedSuffix",
                subtitle = "Due ${CurrencyFormatter.formatPaise(loan.currentOutstandingPaise, currency, forceDecimals = true)} / ${CurrencyFormatter.formatPaise(loan.totalSanctionedPaise, currency, forceDecimals = true)} · ${loan.interestRate}%",
                onClick = { editLoanAccount = loan },
                modifier = Modifier.testTag("setup_loan_${loan.id}"),
              )
            }
          }
          OutlinedButton(
            onClick = { addingLoanAccount = true },
            modifier = Modifier.padding(top = 4.dp).testTag("add_loan_account_button"),
          ) { Text("+ Loan") }

          Spacer(Modifier.height(12.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          Spacer(Modifier.height(10.dp))

          // Insurance Policies
          Text(
            text = "Insurance Policies (${snapshot.insurancePolicies.size})",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = CyanMist,
          )
          if (snapshot.insurancePolicies.isEmpty()) {
            Text(
              text = "No insurance policies added yet.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = 4.dp),
            )
          } else {
            snapshot.insurancePolicies.forEachIndexed { idx, policy ->
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
              val activeSuffix = if (policy.isActive) "" else " (inactive)"
              SetupClickableRow(
                title = "${policy.insuranceType.icon} ${policy.policyName}$activeSuffix",
                subtitle = "Cover ${CurrencyFormatter.formatPaise(policy.sumAssuredPaise, currency, forceDecimals = true)} · ${CurrencyFormatter.formatPaise(policy.premiumAmountPaise, currency, forceDecimals = true)}/${policy.premiumFrequency.label}",
                onClick = { editPolicy = policy },
                modifier = Modifier.testTag("setup_policy_${policy.id}"),
              )
            }
          }
          OutlinedButton(
            onClick = { addingPolicy = true },
            modifier = Modifier.padding(top = 4.dp).testTag("add_policy_button"),
          ) { Text("+ Policy") }
        }
      }

      item {
        AccordionCard(
          title = "Entities",
          expanded = openPanels.contains("ppl"),
          onToggle = { togglePanel("ppl") },
        ) {
          Text(
            text = "Tap any entity to edit details, loan flag, or opening dues.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(6.dp))
          snapshot.persons.forEachIndexed { idx, person ->
            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            val loanTag = if (person.isLoanEntity) "Loan entity · " else ""
            val sub = when {
              person.id == meId -> "This is you"
              person.openingDuePaise > 0L -> "${loanTag}owed you ${CurrencyFormatter.formatPaise(person.openingDuePaise, currency)} at start"
              person.openingDuePaise < 0L -> "${loanTag}you owed ${CurrencyFormatter.formatPaise(-person.openingDuePaise, currency)} at start"
              person.isLoanEntity -> "Loan entity · No opening due"
              else -> "No opening due"
            }
            SetupClickableRow(
              title = "${person.icon} ${person.name}",
              subtitle = sub,
              onClick = { editPerson = person },
              modifier = Modifier.testTag("setup_person_${person.id}"),
            )
          }
          Spacer(Modifier.height(8.dp))
          OutlinedButton(
            onClick = { addingPerson = true },
            modifier = Modifier.testTag("add_person_button"),
          ) { Text("+ Entity") }
        }
      }

      item {
        AccordionCard(
          title = "Categories & sub categories",
          expanded = openPanels.contains("cat"),
          onToggle = { togglePanel("cat") },
        ) {
          Text(
            text = "Hold and drag any row to reorder. Tap a category to expand or collapse; tap a sub-category to edit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))

          val haptic = LocalHapticFeedback.current
          var localCategories by remember { mutableStateOf(orderedCategories) }
          var draggedCatId by remember { mutableStateOf<Long?>(null) }
          var catDragOffsetY by remember { mutableFloatStateOf(0f) }
          val catHeights = remember { mutableStateMapOf<Long, Float>() }

          LaunchedEffect(orderedCategories) {
            if (draggedCatId == null) {
              localCategories = orderedCategories
            }
          }

          val latestLocalCategories by rememberUpdatedState(localCategories)
          val commitCategoryOrder by rememberUpdatedState { ids: List<Long> ->
            vm.reorderCategoriesByIds(ids)
          }

          localCategories.forEach { cat ->
            val subs = (subsByCat[cat.id] ?: emptyList()).sortedBy { it.sortOrder }
            val resolvedBudget = BudgetEngine.resolveCategoryBudgetPaise(
              category = cat,
              subRowsBudgetSum = subs.sumOf { it.monthlyBudgetPaise },
              plannedBudgetBasisPaise = plannedBudgetPaise,
              monthCount = 1,
            )
            val isCatOpen = openCategoryIds.contains(cat.id)
            val isDraggingCat = draggedCatId == cat.id

            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .zIndex(if (isDraggingCat) 2f else 0f)
                .onGloballyPositioned { coords ->
                  catHeights[cat.id] = coords.size.height.toFloat()
                }
                .graphicsLayer {
                  translationY = if (isDraggingCat) catDragOffsetY else 0f
                  shadowElevation = if (isDraggingCat) 10f else 0f
                },
            ) {
              TrackerCard {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("toggle_category_${cat.id}")
                    .pointerInput(cat.id) {
                      detectDragGesturesAfterLongPress(
                        onDragStart = {
                          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                          draggedCatId = cat.id
                          catDragOffsetY = 0f
                        },
                        onDrag = { change, dragAmount ->
                          change.consume()
                          catDragOffsetY += dragAmount.y
                          val list = latestLocalCategories.toMutableList()
                          var curIdx = list.indexOfFirst { it.id == cat.id }
                          if (curIdx >= 0) {
                            while (curIdx < list.lastIndex) {
                              val nextItem = list[curIdx + 1]
                              val threshold = ((catHeights[nextItem.id] ?: 140f) * 0.55f)
                              if (catDragOffsetY > threshold) {
                                val moved = list.removeAt(curIdx)
                                list.add(curIdx + 1, moved)
                                localCategories = list.toList()
                                catDragOffsetY -= (catHeights[nextItem.id] ?: 140f)
                                curIdx += 1
                              } else break
                            }
                            while (curIdx > 0) {
                              val prevItem = list[curIdx - 1]
                              val threshold = ((catHeights[prevItem.id] ?: 140f) * 0.55f)
                              if (catDragOffsetY < -threshold) {
                                val moved = list.removeAt(curIdx)
                                list.add(curIdx - 1, moved)
                                localCategories = list.toList()
                                catDragOffsetY += (catHeights[prevItem.id] ?: 140f)
                                curIdx -= 1
                              } else break
                            }
                          }
                        },
                        onDragEnd = {
                          val finalIds = latestLocalCategories.map { it.id }
                          draggedCatId = null
                          catDragOffsetY = 0f
                          commitCategoryOrder(finalIds)
                        },
                        onDragCancel = {
                          draggedCatId = null
                          catDragOffsetY = 0f
                          localCategories = orderedCategories
                        },
                      )
                    }
                    .clickable {
                      openCategoryIds = if (isCatOpen) openCategoryIds - cat.id else openCategoryIds + cat.id
                    }
                    .padding(vertical = 6.dp),
                ) {
                  Text(
                    text = "${cat.icon} ${cat.name}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${cat.type.label} · ${subs.size} sub" +
                      if (resolvedBudget > 0L) " · ${CurrencyFormatter.formatPaise(resolvedBudget, currency)}/mo" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = categoryTypeColor(cat.type) ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                AnimatedVisibility(visible = isCatOpen) {
                  SubCategoryDragList(
                    category = cat,
                    subs = subs,
                    currency = currency,
                    onEditCategory = { editCategory = cat },
                    onEditSub = { sub -> editSubPair = cat to sub },
                    onAddSub = { editSubPair = cat to null },
                    onCommitOrder = { ids -> vm.reorderSubCategoriesByIds(cat.id, ids) },
                  )
                }
              }
            }
          }

          Spacer(Modifier.height(4.dp))
          OutlinedButton(
            onClick = { addingCategory = true },
            modifier = Modifier.testTag("add_category_button"),
          ) { Text("+ Category") }
        }
      }

      // Section 4: Appearance, Currency & Security
      item {
        AccordionCard(
          title = "Appearance & preferences",
          expanded = openPanels.contains("look"),
          onToggle = { togglePanel("look") },
        ) {
          SegmentedToggle(
            options = listOf(
              SegmentedOption(true, "High Dark"),
              SegmentedOption(false, "Light"),
            ),
            selected = settings.darkTheme,
            onSelect = vm::setDarkTheme,
          )
          Spacer(Modifier.height(10.dp))
          Text("Currency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Spacer(Modifier.height(4.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VaultCurrency.entries.forEach { cur ->
              FilterChip(
                selected = settings.currency == cur,
                onClick = { vm.setCurrency(cur) },
                label = { Text("${cur.symbol} ${cur.code}") },
              )
            }
          }
          Spacer(Modifier.height(10.dp))
          Text(
            text = "Targets: save ${settings.savingsTargetPct}% · wants ≤ ${settings.wantsLimitPct}% · emergency ${settings.emergencyMonths} mo",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(6.dp))
          OutlinedButton(
            onClick = { showTargetsDialog = true },
            modifier = Modifier.testTag("edit_targets_button"),
          ) { Text("Change targets") }

          Spacer(Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Biometric / PIN lock on launch", style = MaterialTheme.typography.bodyMedium)
              Text(
                text = if (settings.hasPinConfigured) "PIN configured" else "Uses device biometric / credential",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(checked = settings.appLockEnabled, onCheckedChange = vm::setAppLockEnabled)
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showPinDialog = true }) {
              Text(if (settings.hasPinConfigured) "Change PIN" else "Set Fallback PIN")
            }
            if (settings.hasPinConfigured) {
              OutlinedButton(onClick = vm::clearPin) { Text("Clear PIN") }
            }
          }
        }
      }

      // Section 5: Backup section (Sub-section 1: Setup backup, Sub-section 2: Entry backup)
      item {
        val dateFmt = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault())
        AccordionCard(
          title = "Backup",
          expanded = openPanels.contains("bak"),
          onToggle = { togglePanel("bak") },
        ) {
          // Sub section 1 - Setup backup
          Text(
            text = "Setup backup",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          )
          Text(
            text = "Save or restore accounts, entities, categories, sub-categories, budget allocations, and recurring rules.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(6.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = { launchDownloadSetupConfig() },
              modifier = Modifier.testTag("download_setup_config_button"),
            ) {
              Text("Download Setup configurations")
            }
            OutlinedButton(
              onClick = { launchUploadSetupConfig() },
              modifier = Modifier.testTag("upload_setup_config_button"),
            ) {
              Text("Upload Setup configurations")
            }
          }

          Spacer(Modifier.height(12.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          Spacer(Modifier.height(10.dp))

          // Sub section 2 - Entry backup
          Text(
            text = "Entry backup",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          )
          Text(
            text = "Export CSV by date & time range, download a sample template covering all sub-categories, import in Update or Replace mode, or erase entries only.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(6.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { showCsvExportDialog = true },
              modifier = Modifier.testTag("export_csv_button"),
            ) {
              Text("Export all to CSV")
            }
            OutlinedButton(
              onClick = {
                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                  addCategory(Intent.CATEGORY_OPENABLE)
                  type = "text/csv"
                  putExtra(Intent.EXTRA_TITLE, "tracker-sample-template-$stamp.csv")
                }
                onLaunchDocumentPicker(intent) { uri ->
                  if (uri != null) vm.exportSampleCsv(uri)
                }
              },
              modifier = Modifier.testTag("export_sample_csv_button"),
            ) {
              Text("Download sample CSV")
            }
            OutlinedButton(
              onClick = { launchImportCsv() },
              modifier = Modifier.testTag("import_csv_button"),
            ) {
              Text("Import CSV")
            }
            OutlinedButton(
              onClick = { showEraseEntriesConfirm = true },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralCrimson),
              modifier = Modifier.testTag("erase_all_button"),
            ) {
              Text("Erase all data")
            }
          }

          Spacer(Modifier.height(12.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          Spacer(Modifier.height(10.dp))

          val lastNote = if (settings.lastBackupTimestamp > 0L) {
            "Last encrypted backup: ${settings.lastBackupFileName} (${dateFmt.format(Date(settings.lastBackupTimestamp))})."
          } else {
            "No encrypted vault backup yet."
          }
          Text(
            text = "Full AES-256 vault backup · $lastNote",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(6.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { showBackupModeDialog = true },
              modifier = Modifier.testTag("backup_drive_button"),
            ) {
              Text("Back up (.enc)")
            }
            OutlinedButton(
              onClick = { showRestorePassDialog = true },
              modifier = Modifier.testTag("restore_backup_button"),
            ) {
              Text("Restore (.enc)")
            }
          }
        }
      }

      // Calculators shortcut
      item {
        TrackerCard {
          Text("Financial calculators", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
          Spacer(Modifier.height(4.dp))
          Text(
            text = "Open the Normal calculator, SIP / Step-up SIP estimator, or Loan EMI & Extra Principal calculator.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          Button(onClick = onOpenCalculators, modifier = Modifier.testTag("setup_open_calculators_button")) {
            Text("Open Calculators (Normal · SIP · Loan)")
          }
        }
      }
    }
  }

  // Account Add / Edit dialog
  if (addingAccount || editAccount != null) {
    val target = editAccount
    val used = target != null && snapshot.transactions.any { it.fromAccountId == target.id || it.toAccountId == target.id }
    AccountEditorDialog(
      existing = target,
      persons = snapshot.persons,
      defaultOwnerId = meId,
      canDelete = target != null && !used,
      currencySymbol = currency.symbol,
      onDismiss = { addingAccount = false; editAccount = null },
      onSave = { acc ->
        vm.saveAccount(acc)
        addingAccount = false
        editAccount = null
      },
      onDelete = target?.let {
        {
          if (used) vm.showToast("This account has entries. Hide it instead.")
          else vm.deleteAccount(it.id)
          editAccount = null
        }
      },
    )
  }

  // Person Add / Edit dialog
  if (addingPerson || editPerson != null) {
    val target = editPerson
    val used = target != null && (
      snapshot.accounts.any { it.ownerPersonId == target.id } ||
        snapshot.transactions.any { tx ->
          tx.personId == target.id || tx.loanPersonId == target.id ||
            SplitCodec.decode(tx.splitJson).any { it.personId == target.id }
        }
      )
    PersonEditorDialog(
      existing = target,
      canDelete = target != null && !target.isSelf && !used,
      currencySymbol = currency.symbol,
      onDismiss = { addingPerson = false; editPerson = null },
      onSave = { p ->
        vm.savePerson(p)
        addingPerson = false
        editPerson = null
      },
      onDelete = target?.let {
        {
          vm.deletePerson(it.id)
          editPerson = null
        }
      },
    )
  }

  // Category Add / Edit dialog
  if (addingCategory || editCategory != null) {
    val target = editCategory
    val subIds = target?.let { cat -> snapshot.subCategories.filter { it.categoryId == cat.id }.map { it.id }.toSet() } ?: emptySet()
    val used = target != null && snapshot.transactions.any { it.subCategoryId in subIds }
    CategoryEditorDialog(
      existing = target,
      nextSortOrder = snapshot.categories.size,
      canEditTypeAndDelete = target == null || !used,
      onDismiss = { addingCategory = false; editCategory = null },
      onSave = { cat ->
        vm.saveCategory(cat)
        addingCategory = false
        editCategory = null
      },
      onDelete = target?.let {
        {
          vm.deleteCategory(it.id)
          editCategory = null
        }
      },
    )
  }

  // Sub-category Add / Edit dialog
  editSubPair?.let { (parentCat, existingSub) ->
    val used = existingSub != null && snapshot.transactions.any { it.subCategoryId == existingSub.id }
    val siblingCount = snapshot.subCategories.count { it.categoryId == parentCat.id }
    SubCategoryEditorDialog(
      existing = existingSub,
      parentCategory = parentCat,
      nextSortOrder = siblingCount,
      canDelete = existingSub != null && !used,
      currencySymbol = currency.symbol,
      onDismiss = { editSubPair = null },
      onSave = { sub ->
        vm.saveSubCategory(sub)
        editSubPair = null
      },
      onDelete = existingSub?.let {
        {
          vm.deleteSubCategory(it.id)
          editSubPair = null
        }
      },
    )
  }

  // Recurring Rule Add / Edit dialog
  if (addingRecurringRule || editRecurringRule != null) {
    val target = editRecurringRule
    RecurringRuleEditorDialog(
      existing = target,
      snapshot = snapshot,
      currencySymbol = currency.symbol,
      onDismiss = {
        addingRecurringRule = false
        editRecurringRule = null
      },
      onSave = { rule ->
        vm.saveRecurringRule(rule)
        addingRecurringRule = false
        editRecurringRule = null
      },
      onDelete = target?.let {
        {
          vm.deleteRecurringRule(it.id)
          editRecurringRule = null
        }
      },
    )
  }

  if (addingAsset || editAsset != null) {
    val target = editAsset
    InvestmentAssetEditorDialog(
      initial = target,
      currency = currency,
      onDismiss = { addingAsset = false; editAsset = null },
      onSave = { asset ->
        vm.saveInvestmentAsset(asset)
        addingAsset = false
        editAsset = null
      },
      onDelete = target?.let {
        {
          vm.deleteInvestmentAsset(it.id)
          editAsset = null
        }
      },
    )
  }

  if (addingLoanAccount || editLoanAccount != null) {
    val target = editLoanAccount
    LoanAccountEditorDialog(
      initial = target,
      currency = currency,
      onDismiss = { addingLoanAccount = false; editLoanAccount = null },
      onSave = { loan ->
        vm.saveLoanAccount(loan)
        addingLoanAccount = false
        editLoanAccount = null
      },
      onDelete = target?.let {
        {
          vm.deleteLoanAccount(it.id)
          editLoanAccount = null
        }
      },
    )
  }

  if (addingPolicy || editPolicy != null) {
    val target = editPolicy
    InsurancePolicyEditorDialog(
      initial = target,
      currency = currency,
      onDismiss = { addingPolicy = false; editPolicy = null },
      onSave = { policy ->
        vm.saveInsurancePolicy(policy)
        addingPolicy = false
        editPolicy = null
      },
      onDelete = target?.let {
        {
          vm.deleteInsurancePolicy(it.id)
          editPolicy = null
        }
      },
    )
  }

  if (showTargetsDialog) {
    TargetsEditorDialog(
      initialSavings = settings.savingsTargetPct,
      initialWants = settings.wantsLimitPct,
      initialEmergencyMonths = settings.emergencyMonths,
      onDismiss = { showTargetsDialog = false },
      onSave = { s, w, e ->
        vm.setTargets(s, w, e)
        showTargetsDialog = false
      },
    )
  }

  if (showPinDialog) {
    PinSetupDialog(
      onDismiss = { showPinDialog = false },
      onSave = { pin ->
        vm.savePin(pin)
        showPinDialog = false
      },
    )
  }

  if (showCsvExportDialog) {
    val stamp = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    CsvExportDialog(
      defaultFileName = "tracker-$stamp.csv",
      transactions = snapshot.transactions,
      onDismiss = { showCsvExportDialog = false },
      onConfirmExport = { fileName, fromMillis, toMillis ->
        showCsvExportDialog = false
        launchExportCsv(fileName, fromMillis, toMillis)
      },
    )
  }

  if (showBackupModeDialog) {
    BackupModeDialog(
      lastBackupFileName = settings.lastBackupFileName,
      hasSavedBackupUri = settings.lastBackupUri.isNotBlank(),
      onDismiss = { showBackupModeDialog = false },
      onSelectMode = { mode ->
        pendingBackupMode = mode
        showBackupModeDialog = false
        showBackupPassDialog = true
      },
    )
  }

  if (showBackupPassDialog) {
    val mode = pendingBackupMode ?: BackupMode.REPLACE_NEW
    val actionLabel = when (mode) {
      BackupMode.UPDATE_SAVED -> "Update ${settings.lastBackupFileName}"
      BackupMode.UPDATE_PICK_FILE -> "Pick File to Update"
      BackupMode.REPLACE_NEW -> "Save / Replace Backup"
    }
    PassphraseDialog(
      isRestore = false,
      confirmLabel = actionLabel,
      onDismiss = {
        showBackupPassDialog = false
        pendingBackupMode = null
      },
      onConfirm = { pass ->
        showBackupPassDialog = false
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        when (mode) {
          BackupMode.UPDATE_SAVED -> {
            val savedUri = runCatching { Uri.parse(settings.lastBackupUri) }.getOrNull()
            if (savedUri != null) {
              vm.exportEncryptedBackup(savedUri, pass)
            } else {
              launchUpdateExistingBackup(pass)
            }
          }
          BackupMode.UPDATE_PICK_FILE -> launchUpdateExistingBackup(pass)
          BackupMode.REPLACE_NEW -> launchCreateBackup(pass, "tracker-backup-$stamp.enc")
        }
        pendingBackupMode = null
      },
    )
  }

  if (showRestorePassDialog) {
    PassphraseDialog(
      isRestore = true,
      onDismiss = { showRestorePassDialog = false },
      onConfirm = { pass ->
        showRestorePassDialog = false
        launchOpenRestore(pass)
      },
    )
  }

  state.csvImportPreview?.let { preview ->
    CsvImportPreviewDialog(
      preview = preview,
      onDismiss = vm::dismissCsvImport,
      onConfirmImport = { skipDup, replaceExisting ->
        vm.confirmCsvImport(skipDup, replaceExisting)
      },
    )
  }

  if (showEraseEntriesConfirm) {
    AlertDialog(
      onDismissRequest = { showEraseEntriesConfirm = false },
      title = { Text("Erase all entries?") },
      text = {
        Text("All transaction entries and investment valuations will be deleted. Accounts, entities, categories, sub-categories, and recurring rules will stay intact.")
      },
      confirmButton = {
        Button(
          onClick = {
            showEraseEntriesConfirm = false
            vm.eraseEntriesOnly()
          },
          colors = ButtonDefaults.buttonColors(containerColor = CoralCrimson),
          modifier = Modifier.testTag("confirm_erase_entries_button"),
        ) { Text("Erase entries") }
      },
      dismissButton = {
        TextButton(onClick = { showEraseEntriesConfirm = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun CategoryAllocationRow(
  category: CategoryEntity,
  subSumPaise: Long,
  plannedBudgetPaise: Long,
  currency: VaultCurrency,
  onSave: (usesPercent: Boolean, percent: Double, directPaise: Long) -> Unit,
) {
  var usesPercent by remember(category.id, category.allocationUsesPercent) {
    mutableStateOf(category.allocationUsesPercent)
  }
  var valueText by remember(category.id, category.allocationUsesPercent, category.budgetPercent, category.monthlyBudgetPaise) {
    mutableStateOf(
      if (category.allocationUsesPercent) {
        if (category.budgetPercent > 0.0) {
          if (category.budgetPercent % 1.0 == 0.0) category.budgetPercent.toLong().toString()
          else category.budgetPercent.toString()
        } else ""
      } else {
        if (category.monthlyBudgetPaise > 0L) CurrencyFormatter.paiseToInputString(category.monthlyBudgetPaise) else ""
      },
    )
  }

  val parsedNumber = valueText.trim().toDoubleOrNull()
  val resolvedPaise = if (usesPercent) {
    val pct = parsedNumber ?: 0.0
    (plannedBudgetPaise * (pct / 100.0)).roundToLong().coerceAtLeast(0L)
  } else {
    val direct = if (valueText.isBlank()) 0L else (CurrencyFormatter.parseToPaise(valueText) ?: 0L)
    if (direct > 0L) direct else subSumPaise
  }

  Column(
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${category.icon} ${category.name}",
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        )
        Text(
          text = "${category.type.label} · Effective: ${CurrencyFormatter.formatPaise(resolvedPaise, currency)}",
          style = MaterialTheme.typography.labelSmall,
          color = categoryTypeColor(category.type) ?: MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (!usesPercent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier
            .clickable { usesPercent = false }
            .testTag("alloc_mode_amt_${category.id}"),
        ) {
          Text(
            text = currency.symbol,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (!usesPercent) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (usesPercent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier
            .clickable { usesPercent = true }
            .testTag("alloc_mode_pct_${category.id}"),
        ) {
          Text(
            text = "%",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (usesPercent) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = valueText,
        onValueChange = { valueText = it },
        label = { Text(if (usesPercent) "% of Budget" else "Direct amount (${currency.symbol})") },
        placeholder = { Text(if (usesPercent) "0" else if (subSumPaise > 0L) "Sub sum ${CurrencyFormatter.paiseToInputString(subSumPaise)}" else "0") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f).testTag("alloc_input_${category.id}"),
      )
      IconButton(
        onClick = {
          if (usesPercent) {
            val pct = (valueText.trim().toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
            onSave(true, pct, category.monthlyBudgetPaise)
          } else {
            val paise = if (valueText.isBlank()) 0L else (CurrencyFormatter.parseToPaise(valueText) ?: 0L)
            onSave(false, category.budgetPercent, paise.coerceAtLeast(0L))
          }
        },
        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("alloc_save_${category.id}"),
      ) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = "Save allocation for ${category.name}",
          tint = ElectricMint,
        )
      }
    }
  }
}

@Composable
private fun ExpectedIncomeRow(
  category: CategoryEntity,
  subSumPaise: Long,
  currency: VaultCurrency,
  onSave: (expectedPaise: Long) -> Unit,
) {
  var valueText by remember(category.id, category.monthlyBudgetPaise) {
    mutableStateOf(
      if (category.monthlyBudgetPaise > 0L) CurrencyFormatter.paiseToInputString(category.monthlyBudgetPaise) else "",
    )
  }

  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = "${category.icon} ${category.name}",
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
      )
      if (subSumPaise > 0L && category.monthlyBudgetPaise == 0L) {
        Text(
          text = "Sub sum: ${CurrencyFormatter.formatPaise(subSumPaise, currency)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    OutlinedTextField(
      value = valueText,
      onValueChange = { valueText = it },
      label = { Text("Expected (${currency.symbol})") },
      placeholder = { Text("0") },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      modifier = Modifier.width(136.dp).testTag("expected_income_input_${category.id}"),
    )
    IconButton(
      onClick = {
        val paise = if (valueText.isBlank()) 0L else (CurrencyFormatter.parseToPaise(valueText) ?: 0L)
        onSave(paise.coerceAtLeast(0L))
      },
      modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("expected_income_save_${category.id}"),
    ) {
      Icon(
        imageVector = Icons.Default.Check,
        contentDescription = "Save expected income for ${category.name}",
        tint = IncomeGreen,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubCategoryDragList(
  category: CategoryEntity,
  subs: List<SubCategoryEntity>,
  currency: VaultCurrency,
  onEditCategory: () -> Unit,
  onEditSub: (SubCategoryEntity) -> Unit,
  onAddSub: () -> Unit,
  onCommitOrder: (List<Long>) -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  var localSubs by remember { mutableStateOf(subs) }
  var draggedSubId by remember { mutableStateOf<Long?>(null) }
  var subDragOffsetY by remember { mutableFloatStateOf(0f) }
  val subHeights = remember { mutableStateMapOf<Long, Float>() }

  LaunchedEffect(subs) {
    if (draggedSubId == null) {
      localSubs = subs
    }
  }

  val latestLocalSubs by rememberUpdatedState(localSubs)
  val latestOnCommit by rememberUpdatedState(onCommitOrder)

  Column(modifier = Modifier.padding(top = 6.dp)) {
    localSubs.forEachIndexed { idx, sub ->
      if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      val isDragging = draggedSubId == sub.id
      val subDesc = "${sub.needWant.label} · " +
        if (sub.monthlyBudgetPaise > 0L) "${CurrencyFormatter.formatPaise(sub.monthlyBudgetPaise, currency)}/mo" else "no sub limit"
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .zIndex(if (isDragging) 2f else 0f)
          .onGloballyPositioned { coords ->
            subHeights[sub.id] = coords.size.height.toFloat()
          }
          .graphicsLayer {
            translationY = if (isDragging) subDragOffsetY else 0f
            shadowElevation = if (isDragging) 8f else 0f
          }
          .testTag("edit_sub_${sub.id}")
          .pointerInput(sub.id) {
            detectDragGesturesAfterLongPress(
              onDragStart = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                draggedSubId = sub.id
                subDragOffsetY = 0f
              },
              onDrag = { change, dragAmount ->
                change.consume()
                subDragOffsetY += dragAmount.y
                val list = latestLocalSubs.toMutableList()
                var curIdx = list.indexOfFirst { it.id == sub.id }
                if (curIdx >= 0) {
                  while (curIdx < list.lastIndex) {
                    val nextItem = list[curIdx + 1]
                    val threshold = ((subHeights[nextItem.id] ?: 96f) * 0.55f)
                    if (subDragOffsetY > threshold) {
                      val moved = list.removeAt(curIdx)
                      list.add(curIdx + 1, moved)
                      localSubs = list.toList()
                      subDragOffsetY -= (subHeights[nextItem.id] ?: 96f)
                      curIdx += 1
                    } else break
                  }
                  while (curIdx > 0) {
                    val prevItem = list[curIdx - 1]
                    val threshold = ((subHeights[prevItem.id] ?: 96f) * 0.55f)
                    if (subDragOffsetY < -threshold) {
                      val moved = list.removeAt(curIdx)
                      list.add(curIdx - 1, moved)
                      localSubs = list.toList()
                      subDragOffsetY += (subHeights[prevItem.id] ?: 96f)
                      curIdx -= 1
                    } else break
                  }
                }
              },
              onDragEnd = {
                val finalIds = latestLocalSubs.map { it.id }
                draggedSubId = null
                subDragOffsetY = 0f
                latestOnCommit(finalIds)
              },
              onDragCancel = {
                draggedSubId = null
                subDragOffsetY = 0f
                localSubs = subs
              },
            )
          }
          .clickable { onEditSub(sub) }
          .padding(vertical = 8.dp),
      ) {
        Text(
          text = "${sub.icon} ${sub.name}",
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        )
        Text(
          text = subDesc,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Spacer(Modifier.height(6.dp))
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      OutlinedButton(
        onClick = onEditCategory,
        modifier = Modifier.testTag("edit_category_${category.id}"),
      ) { Text("Edit category") }
      OutlinedButton(
        onClick = onAddSub,
        modifier = Modifier.testTag("add_sub_${category.id}"),
      ) { Text("+ Sub category") }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun BulkEntryGeneratorContent(
  snapshot: com.example.domain.VaultSnapshot,
  currency: VaultCurrency,
  onGenerate: (
    fromMillis: Long,
    toMillis: Long,
    frequency: RecurrenceFrequency,
    template: TransactionEntity,
  ) -> Unit,
) {
  val zone = remember { ZoneId.systemDefault() }
  val liveAccounts = remember(snapshot.accounts) {
    snapshot.accounts.filter { !it.archived }.ifEmpty { snapshot.accounts }
  }
  val defaultAccId = remember(liveAccounts) {
    liveAccounts.firstOrNull { it.name.contains("slice", ignoreCase = true) }?.id
      ?: liveAccounts.firstOrNull()?.id
  }
  val defaultSub = remember(snapshot.subCategories, snapshot.categories) {
    val firstExpenseCatIds = snapshot.categories.filter { it.type == CategoryType.EXPENSE }.map { it.id }.toSet()
    snapshot.subCategories.firstOrNull { it.categoryId in firstExpenseCatIds }
      ?: snapshot.subCategories.firstOrNull()
  }

  var selectedSubId by remember(snapshot.subCategories) { mutableStateOf(defaultSub?.id) }
  val selectedSub = selectedSubId?.let { snapshot.subCategoryMap[it] }
  val selectedCat = selectedSub?.let { snapshot.categoryMap[it.categoryId] }
  val txType = selectedCat?.type ?: CategoryType.EXPENSE

  var primaryAccId by remember(liveAccounts) { mutableStateOf(defaultAccId) }
  var toAccId by remember(liveAccounts) {
    mutableStateOf(liveAccounts.firstOrNull { it.id != defaultAccId }?.id ?: defaultAccId)
  }
  var personId by remember(snapshot.persons) {
    mutableStateOf(snapshot.selfPerson?.id ?: snapshot.persons.firstOrNull()?.id)
  }
  var loanPersonId by remember(snapshot.persons) {
    mutableStateOf(snapshot.persons.firstOrNull { !it.isSelf }?.id ?: snapshot.persons.firstOrNull()?.id)
  }
  var direction by remember { mutableStateOf(LoanDirection.GIVE) }
  var amountText by remember { mutableStateOf("") }
  var noteText by remember { mutableStateOf("") }
  var important by remember { mutableStateOf(false) }

  var frequency by remember { mutableStateOf(RecurrenceFrequency.MONTHLY) }
  var fromMillis by remember {
    mutableLongStateOf(
      LocalDate.now().withDayOfMonth(1).atTime(0, 0).atZone(zone).toInstant().toEpochMilli(),
    )
  }
  var toMillis by remember {
    mutableLongStateOf(
      LocalDate.now().withDayOfMonth(1).plusMonths(2).atTime(23, 59).atZone(zone).toInstant().toEpochMilli(),
    )
  }

  var showSubDialog by remember { mutableStateOf(false) }
  var showFromAccDialog by remember { mutableStateOf(false) }
  var showToAccDialog by remember { mutableStateOf(false) }
  var showPersonDialog by remember { mutableStateOf(false) }
  var showLoanPersonDialog by remember { mutableStateOf(false) }
  var showFromDatePicker by remember { mutableStateOf(false) }
  var showFromTimePicker by remember { mutableStateOf(false) }
  var showToDatePicker by remember { mutableStateOf(false) }
  var showToTimePicker by remember { mutableStateOf(false) }

  val dateTimeFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }
  val occurrenceCount = remember(fromMillis, toMillis, frequency) {
    BulkEntryGenerator.generateOccurrences(fromMillis, toMillis, frequency, zone).size
  }

  val isIncomingSingle = txType == CategoryType.INCOME ||
    (txType == CategoryType.LOAN && direction == LoanDirection.GET)
  val parsedAmount = CurrencyFormatter.parseToPaise(amountText) ?: 0L

  val templateTx = remember(
    selectedSubId,
    txType,
    primaryAccId,
    toAccId,
    personId,
    loanPersonId,
    direction,
    parsedAmount,
    noteText,
    important,
  ) {
    if (selectedSubId == null || personId == null || parsedAmount <= 0L) null
    else {
      val resolvedFrom = if (txType == CategoryType.TRANSFER || txType == CategoryType.INVESTMENT || !isIncomingSingle) {
        primaryAccId
      } else null
      val resolvedTo = when {
        txType == CategoryType.TRANSFER || txType == CategoryType.INVESTMENT -> toAccId
        isIncomingSingle -> primaryAccId
        else -> null
      }
      TransactionEntity(
        id = 0L,
        timestamp = fromMillis,
        amountPaise = parsedAmount,
        subCategoryId = selectedSubId!!,
        fromAccountId = resolvedFrom,
        toAccountId = resolvedTo,
        personId = personId!!,
        important = important,
        note = noteText.trim(),
        loanDirection = if (txType == CategoryType.LOAN || txType == CategoryType.INVESTMENT) direction else null,
        loanPersonId = if (txType == CategoryType.LOAN || selectedSub?.paysLoan == true) loanPersonId else null,
        recurringRuleId = null,
      )
    }
  }
  val validationError = remember(templateTx, snapshot) {
    templateTx?.let { LedgerEngine.validate(snapshot, it) }
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = "Pick one entry, choose Daily / Monthly / Quarterly / Yearly, and set any past or future date & time range to auto-log all entries at once.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    val subLabel = if (selectedSub != null && selectedCat != null) {
      "${selectedSub.icon} ${selectedSub.name} (${selectedCat.type.label} · ${selectedCat.name})"
    } else "Choose category & sub-category"
    OutlinedButton(
      onClick = { showSubDialog = true },
      modifier = Modifier.fillMaxWidth().testTag("bulk_sub_picker"),
    ) {
      Text(subLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

    if (txType == CategoryType.INVESTMENT || txType == CategoryType.LOAN) {
      SegmentedToggle(
        options = if (txType == CategoryType.INVESTMENT) {
          listOf(SegmentedOption(LoanDirection.GIVE, "Invest money"), SegmentedOption(LoanDirection.GET, "Take money out"))
        } else {
          listOf(SegmentedOption(LoanDirection.GIVE, "I gave"), SegmentedOption(LoanDirection.GET, "I got"))
        },
        selected = direction,
        onSelect = { nextDir ->
          if (txType == CategoryType.INVESTMENT && nextDir != direction) {
            val prevFrom = primaryAccId
            primaryAccId = toAccId
            toAccId = prevFrom
          }
          direction = nextDir
        },
      )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      val accPrompt = when {
        txType == CategoryType.TRANSFER || txType == CategoryType.INVESTMENT -> "From: "
        isIncomingSingle -> "To: "
        else -> "From: "
      }
      val fromName = primaryAccId?.let { snapshot.accountMap[it]?.let { a -> "${a.icon} ${a.name}" } } ?: "Choose account"
      OutlinedButton(
        onClick = { showFromAccDialog = true },
        modifier = Modifier.weight(1f).testTag("bulk_account_picker"),
      ) {
        Text("$accPrompt$fromName", maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      if (txType == CategoryType.TRANSFER || txType == CategoryType.INVESTMENT) {
        val toName = toAccId?.let { snapshot.accountMap[it]?.let { a -> "${a.icon} ${a.name}" } } ?: "Destination"
        OutlinedButton(
          onClick = { showToAccDialog = true },
          modifier = Modifier.weight(1f).testTag("bulk_to_account_picker"),
        ) {
          Text("To: $toName", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }

    if (txType == CategoryType.LOAN || selectedSub?.paysLoan == true) {
      val lpName = loanPersonId?.let { snapshot.personMap[it]?.let { p -> "${p.icon} ${p.name}" } } ?: "Choose entity"
      OutlinedButton(
        onClick = { showLoanPersonDialog = true },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text("Loan with: $lpName", maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = amountText,
        onValueChange = { amountText = it },
        label = { Text("Amount (${currency.symbol})") },
        placeholder = { Text("0") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f).testTag("bulk_amount_input"),
      )
      val pName = personId?.let { snapshot.personMap[it]?.let { p -> "${p.icon} ${p.name}" } } ?: "Entity"
      OutlinedButton(
        onClick = { showPersonDialog = true },
        modifier = Modifier.heightIn(min = 56.dp),
      ) {
        Text(pName, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }

    OutlinedTextField(
      value = noteText,
      onValueChange = { noteText = it.take(200) },
      label = { Text("Description / note") },
      placeholder = { Text("What was it for?") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("bulk_note_input"),
    )

    Row(
      modifier = Modifier.fillMaxWidth().clickable { important = !important },
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Checkbox(checked = important, onCheckedChange = { important = it })
      Text("Mark generated entries as starred / important", style = MaterialTheme.typography.bodySmall)
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

    Text("Repeat frequency", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      listOf(
        RecurrenceFrequency.DAILY,
        RecurrenceFrequency.MONTHLY,
        RecurrenceFrequency.QUARTERLY,
        RecurrenceFrequency.YEARLY,
      ).forEach { freq ->
        FilterChip(
          selected = frequency == freq,
          onClick = { frequency = freq },
          label = { Text(freq.label) },
          modifier = Modifier.testTag("bulk_freq_${freq.name.lowercase()}"),
        )
      }
    }

    // From Date & Time
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("From date & time (past or future)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .clickable { showFromDatePicker = true }
          .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(dateTimeFmt.format(Date(fromMillis)), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Icon(
            imageVector = Icons.Default.CalendarMonth,
            contentDescription = "Pick from date",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clickable { showFromDatePicker = true },
          )
          Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = "Pick from time",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clickable { showFromTimePicker = true },
          )
        }
      }
    }

    // To Date & Time
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("To date & time (past or future)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .clickable { showToDatePicker = true }
          .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(dateTimeFmt.format(Date(toMillis)), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Icon(
            imageVector = Icons.Default.CalendarMonth,
            contentDescription = "Pick to date",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clickable { showToDatePicker = true },
          )
          Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = "Pick to time",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clickable { showToTimePicker = true },
          )
        }
      }
    }

    Text(
      text = if (occurrenceCount >= BulkEntryGenerator.MAX_BULK_OCCURRENCES) {
        "Preview: ${BulkEntryGenerator.MAX_BULK_OCCURRENCES} entries (cap reached)"
      } else {
        "Preview: $occurrenceCount ${if (occurrenceCount == 1) "entry" else "entries"} (${frequency.label})"
      },
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
      color = ElectricMint,
    )

    if (validationError != null && parsedAmount > 0L) {
      Text(
        text = validationError,
        style = MaterialTheme.typography.labelSmall,
        color = CoralCrimson,
      )
    }

    Button(
      onClick = {
        val tx = templateTx ?: return@Button
        if (validationError == null) {
          onGenerate(fromMillis, toMillis, frequency, tx)
        }
      },
      enabled = templateTx != null && validationError == null && occurrenceCount > 0,
      modifier = Modifier.fillMaxWidth().testTag("apply_bulk_update_button"),
    ) {
      Text("Auto-log $occurrenceCount ${if (occurrenceCount == 1) "entry" else "entries"}")
    }
  }

  if (showSubDialog) {
    AlertDialog(
      onDismissRequest = { showSubDialog = false },
      title = { Text("Select sub-category") },
      text = {
        Column(
          modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          snapshot.categories.sortedBy { it.sortOrder }.forEach { c ->
            snapshot.subCategories.filter { it.categoryId == c.id }.sortedBy { it.sortOrder }.forEach { s ->
              TextButton(
                onClick = { selectedSubId = s.id; showSubDialog = false },
                modifier = Modifier.fillMaxWidth(),
              ) { Text("${c.icon} ${c.name} › ${s.icon} ${s.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showSubDialog = false }) { Text("Close") } },
    )
  }

  if (showFromAccDialog) {
    AlertDialog(
      onDismissRequest = { showFromAccDialog = false },
      title = { Text("Select account") },
      text = {
        Column(
          modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          liveAccounts.forEach { a ->
            TextButton(
              onClick = { primaryAccId = a.id; showFromAccDialog = false },
              modifier = Modifier.fillMaxWidth(),
            ) { Text("${a.icon} ${a.name}") }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showFromAccDialog = false }) { Text("Close") } },
    )
  }

  if (showToAccDialog) {
    AlertDialog(
      onDismissRequest = { showToAccDialog = false },
      title = { Text("Destination account") },
      text = {
        Column(
          modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          liveAccounts.forEach { a ->
            TextButton(
              onClick = { toAccId = a.id; showToAccDialog = false },
              modifier = Modifier.fillMaxWidth(),
            ) { Text("${a.icon} ${a.name}") }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showToAccDialog = false }) { Text("Close") } },
    )
  }

  if (showPersonDialog) {
    AlertDialog(
      onDismissRequest = { showPersonDialog = false },
      title = { Text("Entity") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          snapshot.persons.forEach { p ->
            TextButton(
              onClick = { personId = p.id; showPersonDialog = false },
              modifier = Modifier.fillMaxWidth(),
            ) { Text("${p.icon} ${p.name}") }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showPersonDialog = false }) { Text("Close") } },
    )
  }

  if (showLoanPersonDialog) {
    AlertDialog(
      onDismissRequest = { showLoanPersonDialog = false },
      title = { Text("Loan with") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          snapshot.persons.forEach { p ->
            TextButton(
              onClick = { loanPersonId = p.id; showLoanPersonDialog = false },
              modifier = Modifier.fillMaxWidth(),
            ) { Text("${p.icon} ${p.name}") }
          }
        }
      },
      confirmButton = { TextButton(onClick = { showLoanPersonDialog = false }) { Text("Close") } },
    )
  }

  if (showFromDatePicker) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = fromMillis)
    DatePickerDialog(
      onDismissRequest = { showFromDatePicker = false },
      confirmButton = {
        TextButton(onClick = {
          pickerState.selectedDateMillis?.let { picked ->
            val oldTime = Instant.ofEpochMilli(fromMillis).atZone(zone).toLocalTime()
            val newDate = Instant.ofEpochMilli(picked).atZone(ZoneId.of("UTC")).toLocalDate()
            fromMillis = LocalDateTime.of(newDate, oldTime).atZone(zone).toInstant().toEpochMilli()
          }
          showFromDatePicker = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { showFromDatePicker = false }) { Text("Cancel") } },
    ) { DatePicker(state = pickerState) }
  }

  if (showFromTimePicker) {
    val curTime = Instant.ofEpochMilli(fromMillis).atZone(zone).toLocalTime()
    val timeState = rememberTimePickerState(initialHour = curTime.hour, initialMinute = curTime.minute)
    AlertDialog(
      onDismissRequest = { showFromTimePicker = false },
      title = { Text("Select From Time") },
      text = { TimePicker(state = timeState) },
      confirmButton = {
        TextButton(onClick = {
          val date = Instant.ofEpochMilli(fromMillis).atZone(zone).toLocalDate()
          fromMillis = LocalDateTime.of(date, LocalTime.of(timeState.hour, timeState.minute)).atZone(zone).toInstant().toEpochMilli()
          showFromTimePicker = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { showFromTimePicker = false }) { Text("Cancel") } },
    )
  }

  if (showToDatePicker) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = toMillis)
    DatePickerDialog(
      onDismissRequest = { showToDatePicker = false },
      confirmButton = {
        TextButton(onClick = {
          pickerState.selectedDateMillis?.let { picked ->
            val oldTime = Instant.ofEpochMilli(toMillis).atZone(zone).toLocalTime()
            val newDate = Instant.ofEpochMilli(picked).atZone(ZoneId.of("UTC")).toLocalDate()
            toMillis = LocalDateTime.of(newDate, oldTime).atZone(zone).toInstant().toEpochMilli()
          }
          showToDatePicker = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { showToDatePicker = false }) { Text("Cancel") } },
    ) { DatePicker(state = pickerState) }
  }

  if (showToTimePicker) {
    val curTime = Instant.ofEpochMilli(toMillis).atZone(zone).toLocalTime()
    val timeState = rememberTimePickerState(initialHour = curTime.hour, initialMinute = curTime.minute)
    AlertDialog(
      onDismissRequest = { showToTimePicker = false },
      title = { Text("Select To Time") },
      text = { TimePicker(state = timeState) },
      confirmButton = {
        TextButton(onClick = {
          val date = Instant.ofEpochMilli(toMillis).atZone(zone).toLocalDate()
          toMillis = LocalDateTime.of(date, LocalTime.of(timeState.hour, timeState.minute)).atZone(zone).toInstant().toEpochMilli()
          showToTimePicker = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { showToTimePicker = false }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun AccordionCard(
  title: String,
  expanded: Boolean,
  onToggle: () -> Unit,
  content: @Composable () -> Unit,
) {
  TrackerCard {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clickable { onToggle() },
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
    }
    AnimatedVisibility(visible = expanded) {
      Column(modifier = Modifier.padding(top = 10.dp)) {
        content()
      }
    }
  }
}

@Composable
private fun SetupClickableRow(
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clickable { onClick() }
      .padding(vertical = 8.dp),
    verticalArrangement = Arrangement.Center,
  ) {
    Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}
