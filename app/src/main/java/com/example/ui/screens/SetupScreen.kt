package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryType
import com.example.data.local.PersonEntity
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.SplitCodec
import com.example.data.local.SubCategoryEntity
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.domain.BudgetEngine
import com.example.ui.components.BannerTone
import com.example.ui.components.SegmentedOption
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.TrackerBanner
import com.example.ui.components.TrackerCard
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.categoryTypeColor
import com.example.ui.viewmodel.TrackerUiState
import com.example.ui.viewmodel.TrackerViewModel
import java.text.SimpleDateFormat
import java.time.YearMonth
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

  var openPanels by remember { mutableStateOf(setOf("alloc", "rec", "acc", "ppl", "cat", "bak")) }
  var openCategoryIds by remember { mutableStateOf(setOf<Long>()) }
  var pinnedCategoryId by remember { mutableStateOf<Long?>(null) }
  var pinnedSubId by remember { mutableStateOf<Long?>(null) }

  var editAccount by remember { mutableStateOf<AccountEntity?>(null) }
  var addingAccount by remember { mutableStateOf(false) }

  var editPerson by remember { mutableStateOf<PersonEntity?>(null) }
  var addingPerson by remember { mutableStateOf(false) }

  var editCategory by remember { mutableStateOf<CategoryEntity?>(null) }
  var addingCategory by remember { mutableStateOf(false) }

  var editSubPair by remember { mutableStateOf<Pair<CategoryEntity, SubCategoryEntity?>?>(null) }

  var editRecurringRule by remember { mutableStateOf<RecurringRuleEntity?>(null) }
  var addingRecurringRule by remember { mutableStateOf(false) }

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
      it.type == CategoryType.EXPENSE || it.type == CategoryType.INVESTMENT || it.type == CategoryType.LOAN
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
          title = "Section 1 · Budget allocations & expected income",
          expanded = openPanels.contains("alloc"),
          onToggle = { togglePanel("alloc") },
        ) {
          Text(
            text = "Current month 'Budget' sub-category base: ${CurrencyFormatter.formatPaise(plannedBudgetPaise, currency)}",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = if (plannedBudgetPaise > 0L) ElectricMint else WarmAmber,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = "Allocate per category by % of current month Budget or direct amount.",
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
            Text(
              text = "Expected income by category",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = CurrencyFormatter.formatPaise(totalExpectedIncomePaise, currency),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = IncomeGreen,
            )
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
          title = "Section 2 · Recurring setup ($activeCount active)",
          expanded = openPanels.contains("rec"),
          onToggle = { togglePanel("rec") },
        ) {
          Text(
            text = "Automated Daily, Weekly, Monthly, Quarterly, or Yearly schedules. Tap any rule to edit.",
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
              val statusNote = if (rule.isActive) {
                "Next: ${nextFmt.format(Date(rule.nextDueTimestamp))}"
              } else {
                "Paused"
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
                  TextButton(onClick = { vm.runRecurringRuleNow(rule) }) { Text("Log now") }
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

      // Section 3: Accounts, People, Categories & Sub-Categories (click to edit, pin to reorder)
      item {
        AccordionCard(
          title = "Section 3 · Accounts & Banks",
          expanded = openPanels.contains("acc"),
          onToggle = { togglePanel("acc") },
        ) {
          Text(
            text = "Includes Bank, Credit Card, Wallet, Cash, Demat, and Crypto. Tap any account to edit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(6.dp))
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
          Spacer(Modifier.height(8.dp))
          OutlinedButton(
            onClick = { addingAccount = true },
            modifier = Modifier.testTag("add_account_button"),
          ) { Text("+ Account") }
        }
      }

      item {
        AccordionCard(
          title = "People",
          expanded = openPanels.contains("ppl"),
          onToggle = { togglePanel("ppl") },
        ) {
          Text(
            text = "Tap any person to edit details or opening dues.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(6.dp))
          snapshot.persons.forEachIndexed { idx, person ->
            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            val sub = when {
              person.id == meId -> "This is you"
              person.openingDuePaise > 0L -> "owed you ${CurrencyFormatter.formatPaise(person.openingDuePaise, currency)} at start"
              person.openingDuePaise < 0L -> "you owed ${CurrencyFormatter.formatPaise(-person.openingDuePaise, currency)} at start"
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
          ) { Text("+ Person") }
        }
      }

      item {
        AccordionCard(
          title = "Categories & sub categories",
          expanded = openPanels.contains("cat"),
          onToggle = { togglePanel("cat") },
        ) {
          Text(
            text = "Tap the left pin icon to move up/down. Tap any category or sub-category name to edit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))

          orderedCategories.forEachIndexed { catIdx, cat ->
            val subs = (subsByCat[cat.id] ?: emptyList()).sortedBy { it.sortOrder }
            val resolvedBudget = BudgetEngine.resolveCategoryBudgetPaise(
              category = cat,
              subRowsBudgetSum = subs.sumOf { it.monthlyBudgetPaise },
              plannedBudgetBasisPaise = plannedBudgetPaise,
              monthCount = 1,
            )
            val isCatOpen = openCategoryIds.contains(cat.id)
            val isPinned = pinnedCategoryId == cat.id

            TrackerCard(modifier = Modifier.padding(bottom = 6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = { pinnedCategoryId = if (isPinned) null else cat.id },
                  modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("pin_category_${cat.id}"),
                ) {
                  Icon(
                    imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = "Reorder ${cat.name}",
                    tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }

                Column(
                  modifier = Modifier
                    .weight(1f)
                    .clickable { editCategory = cat }
                    .padding(vertical = 6.dp)
                    .testTag("edit_category_${cat.id}"),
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

                if (isPinned) {
                  IconButton(
                    onClick = { vm.moveCategory(cat.id, -1) },
                    enabled = catIdx > 0,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("move_category_up_${cat.id}"),
                  ) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move ${cat.name} up")
                  }
                  IconButton(
                    onClick = { vm.moveCategory(cat.id, 1) },
                    enabled = catIdx < orderedCategories.lastIndex,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("move_category_down_${cat.id}"),
                  ) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move ${cat.name} down")
                  }
                }

                IconButton(
                  onClick = {
                    openCategoryIds = if (isCatOpen) openCategoryIds - cat.id else openCategoryIds + cat.id
                  },
                  modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("toggle_category_${cat.id}"),
                ) {
                  Icon(
                    imageVector = if (isCatOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isCatOpen) "Collapse ${cat.name}" else "Expand ${cat.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              AnimatedVisibility(visible = isCatOpen) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                  subs.forEachIndexed { idx, sub ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    val isSubPinned = pinnedSubId == sub.id
                    val subDesc = "${sub.needWant.label} · " +
                      if (sub.monthlyBudgetPaise > 0L) "${CurrencyFormatter.formatPaise(sub.monthlyBudgetPaise, currency)}/mo" else "no sub limit"
                    Row(
                      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      IconButton(
                        onClick = { pinnedSubId = if (isSubPinned) null else sub.id },
                        modifier = Modifier
                          .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                          .testTag("pin_sub_${sub.id}"),
                      ) {
                        Icon(
                          imageVector = if (isSubPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                          contentDescription = "Reorder ${sub.name}",
                          tint = if (isSubPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                          modifier = Modifier.size(18.dp),
                        )
                      }
                      Column(
                        modifier = Modifier
                          .weight(1f)
                          .clickable { editSubPair = cat to sub }
                          .padding(vertical = 8.dp)
                          .testTag("edit_sub_${sub.id}"),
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
                      if (isSubPinned) {
                        IconButton(
                          onClick = { vm.moveSubCategory(cat.id, sub.id, -1) },
                          enabled = idx > 0,
                          modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("move_sub_up_${sub.id}"),
                        ) {
                          Icon(Icons.Default.ArrowUpward, contentDescription = "Move ${sub.name} up")
                        }
                        IconButton(
                          onClick = { vm.moveSubCategory(cat.id, sub.id, 1) },
                          enabled = idx < subs.lastIndex,
                          modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("move_sub_down_${sub.id}"),
                        ) {
                          Icon(Icons.Default.ArrowDownward, contentDescription = "Move ${sub.name} down")
                        }
                      }
                    }
                  }
                  Spacer(Modifier.height(6.dp))
                  OutlinedButton(
                    onClick = { editSubPair = cat to null },
                    modifier = Modifier.testTag("add_sub_${cat.id}"),
                  ) { Text("+ Sub category") }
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
          title = "Section 4 · Appearance & preferences",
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
          title = "Section 5 · Backup",
          expanded = openPanels.contains("bak"),
          onToggle = { togglePanel("bak") },
        ) {
          // Sub section 1 - Setup backup
          Text(
            text = "Setup backup",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          )
          Text(
            text = "Save or restore accounts, people, categories, sub-categories, budget allocations, and recurring rules.",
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
        Text("All transaction entries and investment valuations will be deleted. Accounts, people, categories, sub-categories, and recurring rules will stay intact.")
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
    val direct = if (valueText.isBlank()) 0L else (CurrencyFormatter.parseToPaise(valueText) ?: category.monthlyBudgetPaise)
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
        placeholder = { Text(if (usesPercent) "e.g. 25" else if (subSumPaise > 0L) "Sub sum ${CurrencyFormatter.paiseToInputString(subSumPaise)}" else "0") },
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

@Composable
private fun AccordionCard(
  title: String,
  expanded: Boolean,
  onToggle: () -> Unit,
  content: @Composable () -> Unit,
) {
  TrackerCard {
    Row(
      modifier = Modifier.fillMaxWidth().clickable { onToggle() },
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
      Icon(
        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
        contentDescription = if (expanded) "Collapse" else "Expand",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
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
