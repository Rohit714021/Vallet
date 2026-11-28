package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryType
import com.example.data.local.SplitCodec
import com.example.data.local.SubCategoryEntity
import com.example.data.local.PersonEntity
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.domain.BudgetEngine
import com.example.domain.TypeBudgetSummary
import com.example.ui.components.SegmentedOption
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.TrackerCard
import com.example.ui.theme.CoralCrimson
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
  modifier: Modifier = Modifier,
) {
  val snapshot = state.snapshot
  val settings = state.settings
  val currency = settings.currency
  val meId = snapshot.selfPerson?.id ?: 0L

  var openPanels by remember { mutableStateOf(setOf("cat")) }
  var openCategoryIds by remember { mutableStateOf(setOf<Long>()) }

  var editAccount by remember { mutableStateOf<AccountEntity?>(null) }
  var addingAccount by remember { mutableStateOf(false) }

  var editPerson by remember { mutableStateOf<PersonEntity?>(null) }
  var addingPerson by remember { mutableStateOf(false) }

  var editCategory by remember { mutableStateOf<CategoryEntity?>(null) }
  var addingCategory by remember { mutableStateOf(false) }

  var editSubPair by remember { mutableStateOf<Pair<CategoryEntity, SubCategoryEntity?>?>(null) }

  var showTargetsDialog by remember { mutableStateOf(false) }
  var showPinDialog by remember { mutableStateOf(false) }
  var showResetConfirm by remember { mutableStateOf(false) }

  var pendingBackupPass by remember { mutableStateOf<String?>(null) }
  var pendingRestorePass by remember { mutableStateOf<String?>(null) }
  var showBackupPassDialog by remember { mutableStateOf(false) }
  var showRestorePassDialog by remember { mutableStateOf(false) }

  val createBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
  ) { uri: Uri? ->
    val pass = pendingBackupPass
    pendingBackupPass = null
    if (uri != null && pass != null) {
      vm.exportEncryptedBackup(uri, pass)
    }
  }

  val openRestoreLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri: Uri? ->
    val pass = pendingRestorePass
    pendingRestorePass = null
    if (uri != null && pass != null) {
      vm.restoreEncryptedBackup(uri, pass)
    }
  }

  val createCsvLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/csv"),
  ) { uri: Uri? ->
    if (uri != null) vm.exportCsv(uri)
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Icon(
                  imageVector = if (isCatOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                  contentDescription = null,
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
            text = "Choose Google Drive in the Android file picker to store an AES-256 encrypted copy of your local database. $lastNote",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { showBackupPassDialog = true }) {
              Text("Back up (Drive or file)")
            }
            OutlinedButton(onClick = { showRestorePassDialog = true }) {
              Text("Restore backup")
            }
            OutlinedButton(onClick = {
              val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
              createCsvLauncher.launch("tracker-$stamp.csv")
            }) {
              Text("Export CSV for Sheets")
            }
            OutlinedButton(
              onClick = { showResetConfirm = true },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralCrimson),
            ) {
              Text("Erase all data")
            }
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

  if (showBackupPassDialog) {
    PassphraseDialog(
      isRestore = false,
      onDismiss = { showBackupPassDialog = false },
      onConfirm = { pass ->
        showBackupPassDialog = false
        pendingBackupPass = pass
        val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        createBackupLauncher.launch("tracker-backup-$stamp.enc")
      },
    )
  }

  if (showRestorePassDialog) {
    PassphraseDialog(
      isRestore = true,
      onDismiss = { showRestorePassDialog = false },
      onConfirm = { pass ->
        showRestorePassDialog = false
        pendingRestorePass = pass
        openRestoreLauncher.launch(arrayOf("*/*"))
      },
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
