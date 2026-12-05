package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.domain.TypeBudgetSummary
import com.example.ui.components.SegmentedOption
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.TrackerCard
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.categoryTypeColor
import com.example.ui.viewmodel.TrackerUiState
import com.example.ui.viewmodel.TrackerViewModel
import java.text.SimpleDateFormat
import java.time.YearMonth
import java.util.Date
import java.util.Locale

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

  var openPanels by remember { mutableStateOf(setOf("rec", "acc", "ppl", "cat", "bak")) }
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

  var showTargetsDialog by remember { mutableStateOf(false) }
  var showPinDialog by remember { mutableStateOf(false) }
  var showResetConfirm by remember { mutableStateOf(false) }

  val context = androidx.compose.ui.platform.LocalContext.current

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
      if (uri != null) {
        vm.restoreEncryptedBackup(uri, pass)
      }
    }
  }

  fun launchExportCsv(fileName: String) {
    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = "text/csv"
      putExtra(Intent.EXTRA_TITLE, fileName)
    }
    onLaunchDocumentPicker(intent) { uri ->
      if (uri != null) vm.exportCsv(uri)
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

  val planTotals = remember(snapshot) {
    BudgetEngine.totals(BudgetEngine.monthRows(snapshot, YearMonth.now()))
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
      // 0. Recurring transactions
      item {
        val activeCount = snapshot.recurringRules.count { it.isActive }
        val nextFmt = remember { SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault()) }
        AccordionCard(
          title = "Recurring transactions ($activeCount active)",
          expanded = openPanels.contains("rec"),
          onToggle = { togglePanel("rec") },
        ) {
          Text(
            text = "Automated Daily, Weekly, Monthly, or Quarterly expenses and income added automatically when due.",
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
                  .padding(vertical = 8.dp),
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
                  TextButton(onClick = { editRecurringRule = rule }) { Text("Edit") }
                }
              }
            }
          }

          Spacer(Modifier.height(8.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { addingRecurringRule = true }) { Text("+ Recurring rule") }
            if (activeCount > 0) {
              OutlinedButton(onClick = { vm.processDueRecurringRules(silentIfZero = false) }) {
                Text("Check due now")
              }
            }
          }
        }
      }

      // 1. Banks and accounts
      item {
        AccordionCard(
          title = "Banks and accounts",
          expanded = openPanels.contains("acc"),
          onToggle = { togglePanel("acc") },
        ) {
          snapshot.accounts.forEachIndexed { idx, acc ->
            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            val ownerName = snapshot.personMap[acc.ownerPersonId]?.name ?: "Me"
            val title = "${acc.icon} ${acc.name}" + if (acc.archived) " (hidden)" else ""
            val sub = "$ownerName · opening ${CurrencyFormatter.formatPaise(acc.openingBalancePaise, currency)}"
            SetupItemRow(title = title, subtitle = sub, onClick = { editAccount = acc })
          }
          Spacer(Modifier.height(8.dp))
          OutlinedButton(onClick = { addingAccount = true }) { Text("+ Account") }
        }
      }

      // 2. Persons
      item {
        AccordionCard(
          title = "Persons",
          expanded = openPanels.contains("ppl"),
          onToggle = { togglePanel("ppl") },
        ) {
          snapshot.persons.forEachIndexed { idx, person ->
            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            val sub = when {
              person.id == meId -> "This is you"
              person.openingDuePaise > 0L -> "owed you ${CurrencyFormatter.formatPaise(person.openingDuePaise, currency)} at start"
              person.openingDuePaise < 0L -> "you owed ${CurrencyFormatter.formatPaise(-person.openingDuePaise, currency)} at start"
              else -> "No opening due"
            }
            SetupItemRow(title = "${person.icon} ${person.name}", subtitle = sub, onClick = { editPerson = person })
          }
          Spacer(Modifier.height(8.dp))
          OutlinedButton(onClick = { addingPerson = true }) { Text("+ Person") }
        }
      }

      // 3. Categories, sub categories and budgets
      item {
        val incPlan = planTotals[CategoryType.INCOME]?.budgetPaise ?: 0L
        val expPlan = planTotals[CategoryType.EXPENSE]?.budgetPaise ?: 0L
        val invPlan = planTotals[CategoryType.INVESTMENT]?.budgetPaise ?: 0L
        val loanPlan = planTotals[CategoryType.LOAN]?.budgetPaise ?: 0L

        AccordionCard(
          title = "Categories, sub categories and budgets",
          expanded = openPanels.contains("cat"),
          onToggle = { togglePanel("cat") },
        ) {
          Text(
            text = "Monthly plan: income ${CurrencyFormatter.formatPaise(incPlan, currency)}, expense ${CurrencyFormatter.formatPaise(expPlan, currency)}, investment ${CurrencyFormatter.formatPaise(invPlan, currency)}, loan ${CurrencyFormatter.formatPaise(loanPlan, currency)}.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))

          snapshot.categories.sortedBy { it.sortOrder }.forEach { cat ->
            val subs = snapshot.subCategories.filter { it.categoryId == cat.id }.sortedBy { it.sortOrder }
            val catBudget = subs.sumOf { it.monthlyBudgetPaise }
            val isCatOpen = openCategoryIds.contains(cat.id)

            TrackerCard(modifier = Modifier.padding(bottom = 6.dp)) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable {
                    openCategoryIds = if (isCatOpen) openCategoryIds - cat.id else openCategoryIds + cat.id
                  },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${cat.icon} ${cat.name}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                  Text(
                    text = "${cat.type.label} · ${subs.size} sub" + if (catBudget > 0L) " · ${CurrencyFormatter.formatPaise(catBudget, currency)}/month" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = categoryTypeColor(cat.type) ?: MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(
                  onClick = { editCategory = cat },
                  modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("edit_category_${cat.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit ${cat.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Icon(
                  imageVector = if (isCatOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                  contentDescription = if (isCatOpen) "Collapse ${cat.name}" else "Expand ${cat.name}",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              AnimatedVisibility(visible = isCatOpen) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                  subs.forEachIndexed { idx, sub ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    val subDesc = "${sub.needWant.label} · " +
                      if (sub.monthlyBudgetPaise > 0L) "${CurrencyFormatter.formatPaise(sub.monthlyBudgetPaise, currency)} per month" else "no budget"
                    SetupItemRow(
                      title = "${sub.icon} ${sub.name}",
                      subtitle = subDesc,
                      onClick = { editSubPair = cat to sub },
                    )
                  }
                  Spacer(Modifier.height(6.dp))
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editSubPair = cat to null }) { Text("+ Sub category") }
                    OutlinedButton(onClick = { editCategory = cat }) { Text("Edit category") }
                  }
                }
              }
            }
          }

          Spacer(Modifier.height(4.dp))
          OutlinedButton(onClick = { addingCategory = true }) { Text("+ Category") }
        }
      }

      // 4. Appearance, Currency & Lock
      item {
        AccordionCard(
          title = "Appearance, currency & security",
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

      // 5. Targets for suggestions
      item {
        AccordionCard(
          title = "Targets for suggestions",
          expanded = openPanels.contains("tgt"),
          onToggle = { togglePanel("tgt") },
        ) {
          Text(
            text = "Save at least ${settings.savingsTargetPct}% · wants under ${settings.wantsLimitPct}% · emergency fund ${settings.emergencyMonths} months.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          OutlinedButton(onClick = { showTargetsDialog = true }) { Text("Change targets") }
        }
      }

      // 6. Backup and export (Google Drive encrypted backup & CSV)
      item {
        val dateFmt = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault())
        AccordionCard(
          title = "Backup and export",
          expanded = openPanels.contains("bak"),
          onToggle = { togglePanel("bak") },
        ) {
          val lastNote = if (settings.lastBackupTimestamp > 0L) {
            "Last encrypted backup: ${settings.lastBackupFileName} (${dateFmt.format(Date(settings.lastBackupTimestamp))})."
          } else {
            "No backup yet."
          }
          Text(
            text = "Choose Google Drive or local storage to save an AES-256 encrypted copy of your database, export all transactions to CSV, or import historical transactions from CSV. $lastNote",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = { showBackupModeDialog = true },
              modifier = Modifier.testTag("backup_drive_button"),
            ) {
              Text("Back up (Drive or file)")
            }
            OutlinedButton(
              onClick = { showRestorePassDialog = true },
              modifier = Modifier.testTag("restore_backup_button"),
            ) {
              Text("Restore backup")
            }
            OutlinedButton(
              onClick = {
                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                launchExportCsv("tracker-$stamp.csv")
              },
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
              onClick = { showResetConfirm = true },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralCrimson),
              modifier = Modifier.testTag("erase_all_button"),
            ) {
              Text("Erase all data")
            }
          }
        }
      }

      // 7. Financial Calculators Panel
      item {
        TrackerCard {
          Text("Financial calculators", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
          Spacer(Modifier.height(4.dp))
          Text(
            text = "Open the Normal calculator, SIP mutual fund estimator, or Loan Interest / EMI calculator.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          Button(onClick = onOpenCalculators) {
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
      onConfirmImport = vm::confirmCsvImport,
    )
  }

  if (showResetConfirm) {
    AlertDialog(
      onDismissRequest = { showResetConfirm = false },
      title = { Text("Erase all data?") },
      text = { Text("All entries, accounts and settings are removed. Back up first.") },
      confirmButton = {
        Button(
          onClick = {
            showResetConfirm = false
            vm.resetAllData()
          },
          colors = ButtonDefaults.buttonColors(containerColor = CoralCrimson),
        ) { Text("Erase") }
      },
      dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") } },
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
private fun SetupItemRow(
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = 48.dp)
      .clickable { onClick() }
      .padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
      Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Icon(
      imageVector = Icons.Default.Edit,
      contentDescription = "Edit $title",
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
