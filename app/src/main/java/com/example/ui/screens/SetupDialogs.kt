package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountEntity
import com.example.data.local.AccountKind
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryType
import com.example.data.local.NeedWantType
import com.example.data.local.PersonEntity
import com.example.data.local.SubCategoryEntity
import com.example.data.local.TransactionEntity
import com.example.data.prefs.CurrencyFormatter
import com.example.domain.CsvImportPreview
import com.example.ui.components.EmojiPickerGrid
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.WarmAmber
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountEditorDialog(
  existing: AccountEntity?,
  persons: List<PersonEntity>,
  defaultOwnerId: Long,
  canDelete: Boolean,
  currencySymbol: String,
  onDismiss: () -> Unit,
  onSave: (AccountEntity) -> Unit,
  onDelete: (() -> Unit)?,
) {
  var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
  var icon by remember(existing?.id) { mutableStateOf(existing?.icon ?: "🏦") }
  var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: AccountKind.BANK) }
  var ownerId by remember(existing?.id, defaultOwnerId) { mutableStateOf(existing?.ownerPersonId ?: defaultOwnerId) }
  var openingText by remember(existing?.id) { mutableStateOf(existing?.let { CurrencyFormatter.paiseToInputString(it.openingBalancePaise) } ?: "") }
  var archived by remember(existing?.id) { mutableStateOf(existing?.archived ?: false) }

  var kindExpanded by remember { mutableStateOf(false) }
  var ownerExpanded by remember { mutableStateOf(false) }

  val openingPaise = if (openingText.isBlank()) 0L else CurrencyFormatter.parseToPaise(openingText)
  val openingError = openingText.isNotBlank() && openingPaise == null

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing != null) "Edit account" else "New account") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = icon,
          onValueChange = { icon = it.take(8) },
          label = { Text("Icon (emoji)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        EmojiPickerGrid(onSelectEmoji = { icon = it })

        ExposedDropdownMenuBox(expanded = kindExpanded, onExpandedChange = { kindExpanded = !kindExpanded }) {
          OutlinedTextField(
            value = kind.label,
            onValueChange = {},
            readOnly = true,
            label = { Text("Type") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = kindExpanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = kindExpanded, onDismissRequest = { kindExpanded = false }) {
            AccountKind.entries.forEach { k ->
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

        ExposedDropdownMenuBox(expanded = ownerExpanded, onExpandedChange = { ownerExpanded = !ownerExpanded }) {
          val ownerName = persons.firstOrNull { it.id == ownerId }?.name ?: "Me"
          OutlinedTextField(
            value = ownerName,
            onValueChange = {},
            readOnly = true,
            label = { Text("Belongs to") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = ownerExpanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = ownerExpanded, onDismissRequest = { ownerExpanded = false }) {
            persons.forEach { p ->
              DropdownMenuItem(
                text = { Text("${p.icon} ${p.name}") },
                onClick = {
                  ownerId = p.id
                  ownerExpanded = false
                },
              )
            }
          }
        }

        OutlinedTextField(
          value = openingText,
          onValueChange = { openingText = it },
          label = { Text("Opening balance $currencySymbol (negative for card dues)") },
          isError = openingError,
          supportingText = if (openingError) {
            { Text("Enter a valid number (e.g. 5000 or -1200)") }
          } else null,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
          modifier = Modifier.fillMaxWidth(),
        )

        Row(
          modifier = Modifier.fillMaxWidth().clickable { archived = !archived },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = archived, onCheckedChange = { archived = it })
          Text("Hide from entry form", style = MaterialTheme.typography.bodyMedium)
        }
        if (existing != null && !canDelete) {
          Text(
            text = "Delete is disabled because entries reference this account. You can hide it above.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (name.isNotBlank() && openingPaise != null) {
            onSave(
              AccountEntity(
                id = existing?.id ?: 0L,
                name = name.trim(),
                icon = icon.ifBlank { "🏦" },
                kind = kind,
                ownerPersonId = ownerId,
                openingBalancePaise = openingPaise,
                archived = archived,
              ),
            )
          }
        },
        enabled = name.isNotBlank() && openingPaise != null,
      ) { Text("Save") }
    },
    dismissButton = {
      Row {
        if (existing != null && onDelete != null && canDelete) {
          TextButton(
            onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = CoralCrimson),
          ) { Text("Delete") }
        }
        TextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )
}

@Composable
fun PersonEditorDialog(
  existing: PersonEntity?,
  canDelete: Boolean,
  currencySymbol: String,
  onDismiss: () -> Unit,
  onSave: (PersonEntity) -> Unit,
  onDelete: (() -> Unit)?,
) {
  var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
  var icon by remember(existing?.id) { mutableStateOf(existing?.icon ?: "👤") }
  var dueText by remember(existing?.id) { mutableStateOf(existing?.let { CurrencyFormatter.paiseToInputString(it.openingDuePaise) } ?: "") }
  var isLoanEntity by remember(existing?.id) { mutableStateOf(existing?.isLoanEntity ?: false) }

  val duePaise = if (dueText.isBlank()) 0L else CurrencyFormatter.parseToPaise(dueText)
  val dueError = dueText.isNotBlank() && duePaise == null

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing != null) "Edit entity" else "New entity") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Entity name (person, lender, broker, etc.)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = icon,
          onValueChange = { icon = it.take(8) },
          label = { Text("Icon (emoji)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        EmojiPickerGrid(onSelectEmoji = { icon = it })

        if (existing?.isSelf != true) {
          OutlinedTextField(
            value = dueText,
            onValueChange = { dueText = it },
            label = { Text("Already due at start $currencySymbol (+ they owe you, − you owe)") },
            isError = dueError,
            supportingText = if (dueError) {
              { Text("Enter a valid number (e.g. +500 or -200)") }
            } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier = Modifier.fillMaxWidth().clickable { isLoanEntity = !isLoanEntity },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(checked = isLoanEntity, onCheckedChange = { isLoanEntity = it })
            Text("Loan entity (show loan statistics instead of investment table)", style = MaterialTheme.typography.bodySmall)
          }
          if (existing != null && !canDelete) {
            Text(
              text = "Delete is disabled while this entity is linked to accounts or entries.",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (name.isNotBlank() && duePaise != null) {
            onSave(
              PersonEntity(
                id = existing?.id ?: 0L,
                name = name.trim(),
                icon = icon.ifBlank { "👤" },
                isSelf = existing?.isSelf ?: false,
                openingDuePaise = if (existing?.isSelf == true) 0L else duePaise,
                isLoanEntity = if (existing?.isSelf == true) false else isLoanEntity,
              ),
            )
          }
        },
        enabled = name.isNotBlank() && duePaise != null,
      ) { Text("Save") }
    },
    dismissButton = {
      Row {
        if (existing != null && !existing.isSelf && onDelete != null && canDelete) {
          TextButton(
            onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = CoralCrimson),
          ) { Text("Delete") }
        }
        TextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryEditorDialog(
  existing: CategoryEntity?,
  nextSortOrder: Int,
  canEditTypeAndDelete: Boolean,
  onDismiss: () -> Unit,
  onSave: (CategoryEntity) -> Unit,
  onDelete: (() -> Unit)?,
) {
  var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
  var icon by remember(existing?.id) { mutableStateOf(existing?.icon ?: "📁") }
  var type by remember(existing?.id) { mutableStateOf(existing?.type ?: CategoryType.EXPENSE) }
  var typeExpanded by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing != null) "Edit category" else "New category") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = icon,
          onValueChange = { icon = it.take(8) },
          label = { Text("Icon (emoji)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        EmojiPickerGrid(onSelectEmoji = { icon = it })

        if (canEditTypeAndDelete) {
          ExposedDropdownMenuBox(expanded = typeExpanded, onExpandedChange = { typeExpanded = !typeExpanded }) {
            OutlinedTextField(
              value = type.label,
              onValueChange = {},
              readOnly = true,
              label = { Text("Type") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded) },
              modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = typeExpanded, onDismissRequest = { typeExpanded = false }) {
              CategoryType.entries.forEach { t ->
                DropdownMenuItem(
                  text = { Text(t.label) },
                  onClick = {
                    type = t
                    typeExpanded = false
                  },
                )
              }
            }
          }
        } else {
          Text(
            text = "Type (${type.label}) & Delete are locked because entries already use this category.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (name.isNotBlank()) {
            onSave(
              CategoryEntity(
                id = existing?.id ?: 0L,
                name = name.trim(),
                icon = icon.ifBlank { "📁" },
                type = type,
                sortOrder = existing?.sortOrder ?: nextSortOrder,
                monthlyBudgetPaise = existing?.monthlyBudgetPaise ?: 0L,
                allocationUsesPercent = existing?.allocationUsesPercent ?: false,
                budgetPercent = existing?.budgetPercent ?: 0.0,
              ),
            )
          }
        },
        enabled = name.isNotBlank(),
      ) { Text("Save") }
    },
    dismissButton = {
      Row {
        if (existing != null && onDelete != null && canEditTypeAndDelete) {
          TextButton(
            onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = CoralCrimson),
          ) { Text("Delete") }
        }
        TextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubCategoryEditorDialog(
  existing: SubCategoryEntity?,
  parentCategory: CategoryEntity,
  nextSortOrder: Int,
  canDelete: Boolean,
  currencySymbol: String,
  onDismiss: () -> Unit,
  onSave: (SubCategoryEntity) -> Unit,
  onDelete: (() -> Unit)?,
) {
  var name by remember(existing?.id, parentCategory.id) { mutableStateOf(existing?.name ?: "") }
  var icon by remember(existing?.id, parentCategory.id) { mutableStateOf(existing?.icon ?: "⭐") }
  var budgetText by remember(existing?.id, parentCategory.id) { mutableStateOf(existing?.let { CurrencyFormatter.paiseToInputString(it.monthlyBudgetPaise) } ?: "") }
  var needWant by remember(existing?.id, parentCategory.id) { mutableStateOf(existing?.needWant ?: NeedWantType.NEED) }
  var paysLoan by remember(existing?.id, parentCategory.id) { mutableStateOf(existing?.paysLoan ?: false) }
  var openingInvText by remember(existing?.id, parentCategory.id) { mutableStateOf(existing?.let { CurrencyFormatter.paiseToInputString(it.openingInvestedPaise) } ?: "") }
  var nwExpanded by remember { mutableStateOf(false) }

  val budgetPaise = if (budgetText.isBlank()) 0L else CurrencyFormatter.parseToPaise(budgetText)
  val openInvPaise = if (openingInvText.isBlank()) 0L else CurrencyFormatter.parseToPaise(openingInvText)
  val budgetError = budgetText.isNotBlank() && (budgetPaise == null || budgetPaise < 0L)
  val openInvError = openingInvText.isNotBlank() && (openInvPaise == null || openInvPaise < 0L)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing != null) "Edit sub category" else "New sub category in ${parentCategory.name}") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = icon,
          onValueChange = { icon = it.take(8) },
          label = { Text("Icon (emoji)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        EmojiPickerGrid(onSelectEmoji = { icon = it })

        OutlinedTextField(
          value = budgetText,
          onValueChange = { budgetText = it },
          label = { Text(if (parentCategory.type == CategoryType.INCOME) "Expected per month $currencySymbol" else "Monthly budget $currencySymbol") },
          isError = budgetError,
          supportingText = if (budgetError) {
            { Text("Enter a valid positive amount") }
          } else null,
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )

        ExposedDropdownMenuBox(expanded = nwExpanded, onExpandedChange = { nwExpanded = !nwExpanded }) {
          OutlinedTextField(
            value = needWant.label,
            onValueChange = {},
            readOnly = true,
            label = { Text("Need or want") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = nwExpanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(expanded = nwExpanded, onDismissRequest = { nwExpanded = false }) {
            NeedWantType.entries.forEach { nw ->
              DropdownMenuItem(
                text = { Text(nw.label) },
                onClick = {
                  needWant = nw
                  nwExpanded = false
                },
              )
            }
          }
        }

        if (parentCategory.type == CategoryType.EXPENSE) {
          Row(
            modifier = Modifier.fillMaxWidth().clickable { paysLoan = !paysLoan },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(checked = paysLoan, onCheckedChange = { paysLoan = it })
            Text("Pays down a loan (reduces what you owe the lender)", style = MaterialTheme.typography.bodySmall)
          }
        }

        if (parentCategory.type == CategoryType.INVESTMENT) {
          OutlinedTextField(
            value = openingInvText,
            onValueChange = { openingInvText = it },
            label = { Text("Already invested before using app $currencySymbol") },
            isError = openInvError,
            supportingText = if (openInvError) {
              { Text("Enter a valid positive amount") }
            } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
          )
        }

        if (existing != null && !canDelete) {
          Text(
            text = "Delete is disabled because entries already use this sub category.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    confirmButton = {
      val valid = name.isNotBlank() && budgetPaise != null && budgetPaise >= 0L && openInvPaise != null && openInvPaise >= 0L
      Button(
        onClick = {
          if (budgetPaise != null && openInvPaise != null) {
            onSave(
              SubCategoryEntity(
                id = existing?.id ?: 0L,
                categoryId = parentCategory.id,
                name = name.trim(),
                icon = icon.ifBlank { "•" },
                monthlyBudgetPaise = budgetPaise,
                needWant = needWant,
                paysLoan = paysLoan,
                openingInvestedPaise = openInvPaise,
                sortOrder = existing?.sortOrder ?: nextSortOrder,
              ),
            )
          }
        },
        enabled = valid,
      ) { Text("Save") }
    },
    dismissButton = {
      Row {
        if (existing != null && onDelete != null && canDelete) {
          TextButton(
            onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = CoralCrimson),
          ) { Text("Delete") }
        }
        TextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )
}

@Composable
fun TargetsEditorDialog(
  initialSavings: Int,
  initialWants: Int,
  initialEmergencyMonths: Int,
  onDismiss: () -> Unit,
  onSave: (Int, Int, Int) -> Unit,
) {
  var savings by remember { mutableStateOf(initialSavings.toString()) }
  var wants by remember { mutableStateOf(initialWants.toString()) }
  var emergency by remember { mutableStateOf(initialEmergencyMonths.toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Targets") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = savings,
          onValueChange = { savings = it },
          label = { Text("Save at least (% of income)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = wants,
          onValueChange = { wants = it },
          label = { Text("Wants at most (% of income)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = emergency,
          onValueChange = { emergency = it },
          label = { Text("Emergency fund (months of needs)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      val s = savings.toIntOrNull()
      val w = wants.toIntOrNull()
      val e = emergency.toIntOrNull()
      val ok = s != null && s in 0..100 && w != null && w in 0..100 && e != null && e >= 0
      Button(
        onClick = { if (s != null && w != null && e != null) onSave(s, w, e) },
        enabled = ok,
      ) { Text("Save") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

enum class BackupMode {
  UPDATE_SAVED,
  UPDATE_PICK_FILE,
  REPLACE_NEW,
}

@Composable
fun BackupModeDialog(
  lastBackupFileName: String,
  hasSavedBackupUri: Boolean,
  onDismiss: () -> Unit,
  onSelectMode: (BackupMode) -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Update or replace backup?") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Update an existing encrypted .enc backup file in Drive/Storage, or save a new replacement backup file.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (hasSavedBackupUri && lastBackupFileName.isNotBlank()) {
          Button(
            onClick = { onSelectMode(BackupMode.UPDATE_SAVED) },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Update $lastBackupFileName")
          }
        }
        androidx.compose.material3.OutlinedButton(
          onClick = { onSelectMode(BackupMode.UPDATE_PICK_FILE) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Update existing backup file…")
        }
        androidx.compose.material3.OutlinedButton(
          onClick = { onSelectMode(BackupMode.REPLACE_NEW) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Replace with new backup file")
        }
      }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun PassphraseDialog(
  isRestore: Boolean,
  confirmLabel: String? = null,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var pass1 by remember { mutableStateOf("") }
  var pass2 by remember { mutableStateOf("") }
  val valid = if (isRestore) pass1.isNotEmpty() else (pass1.length >= 4 && pass1 == pass2)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isRestore) "Decrypt & Restore Backup" else "Encrypt Backup for Drive") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = if (isRestore) {
            "Enter the passphrase used when creating your .enc backup. Restoring will replace current local data."
          } else {
            "Your local database is encrypted with AES-256-GCM before saving to Google Drive or Storage."
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = pass1,
          onValueChange = { pass1 = it },
          label = { Text("Passphrase (min 4 chars)") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (!isRestore) {
          OutlinedTextField(
            value = pass2,
            onValueChange = { pass2 = it },
            label = { Text("Repeat passphrase") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    },
    confirmButton = {
      Button(onClick = { onConfirm(pass1) }, enabled = valid) {
        Text(confirmLabel ?: if (isRestore) "Choose Backup File" else "Save to Drive / File")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun PinSetupDialog(
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var pin by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Set 4-Digit App PIN") },
    text = {
      OutlinedTextField(
        value = pin,
        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
        label = { Text("PIN (4–6 digits)") },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      Button(onClick = { onSave(pin) }, enabled = pin.length >= 4) { Text("Save PIN") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CsvExportDialog(
  defaultFileName: String,
  transactions: List<TransactionEntity>,
  onDismiss: () -> Unit,
  onConfirmExport: (fileName: String, fromMillis: Long?, toMillis: Long?) -> Unit,
) {
  val zone = remember { ZoneId.systemDefault() }
  val minTxMillis = remember(transactions) {
    val minTs = transactions.minOfOrNull { it.timestamp } ?: System.currentTimeMillis()
    val d = Instant.ofEpochMilli(minTs).atZone(zone).toLocalDate()
    d.atStartOfDay(zone).toInstant().toEpochMilli()
  }
  val maxTxMillis = remember(transactions) {
    val maxTs = maxOf(transactions.maxOfOrNull { it.timestamp } ?: System.currentTimeMillis(), System.currentTimeMillis())
    val d = Instant.ofEpochMilli(maxTs).atZone(zone).toLocalDate()
    d.atTime(23, 59, 59, 999_000_000).atZone(zone).toInstant().toEpochMilli()
  }

  var fileName by remember { mutableStateOf(defaultFileName) }
  var fromMillis by remember { mutableLongStateOf(minTxMillis) }
  var toMillis by remember { mutableLongStateOf(maxTxMillis) }

  var pickFromDate by remember { mutableStateOf(false) }
  var pickFromTime by remember { mutableStateOf(false) }
  var pickToDate by remember { mutableStateOf(false) }
  var pickToTime by remember { mutableStateOf(false) }

  val fmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault()) }
  val matchingCount = remember(transactions, fromMillis, toMillis) {
    val startMs = minOf(fromMillis, toMillis)
    val endMs = maxOf(fromMillis, toMillis)
    transactions.count { it.timestamp in startMs..endMs }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Export entries to CSV") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = fileName,
          onValueChange = { fileName = it },
          label = { Text("Filename") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("csv_export_filename_input"),
        )

        RangeDateTimeBox(
          label = "From (default 00:00)",
          display = fmt.format(Date(fromMillis)),
          onPickDate = { pickFromDate = true },
          onPickTime = { pickFromTime = true },
          tagPrefix = "csv_export_from",
        )
        RangeDateTimeBox(
          label = "To (default 23:59)",
          display = fmt.format(Date(toMillis)),
          onPickDate = { pickToDate = true },
          onPickTime = { pickToTime = true },
          tagPrefix = "csv_export_to",
        )

        Text(
          text = "$matchingCount ${if (matchingCount == 1) "entry" else "entries"} in selected range",
          style = MaterialTheme.typography.labelMedium,
          color = ElectricMint,
        )
      }
    },
    confirmButton = {
      val cleanName = fileName.trim().let { if (it.endsWith(".csv", ignoreCase = true)) it else "$it.csv" }
      Button(
        onClick = {
          onConfirmExport(cleanName, minOf(fromMillis, toMillis), maxOf(fromMillis, toMillis))
        },
        enabled = fileName.trim().isNotEmpty(),
        modifier = Modifier.testTag("csv_export_confirm_button"),
      ) {
        Text("Download CSV")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )

  if (pickFromDate) {
    val dp = rememberDatePickerState(initialSelectedDateMillis = fromMillis)
    DatePickerDialog(
      onDismissRequest = { pickFromDate = false },
      confirmButton = {
        TextButton(onClick = {
          dp.selectedDateMillis?.let { ms ->
            val oldTime = Instant.ofEpochMilli(fromMillis).atZone(zone).toLocalTime()
            val newDate = Instant.ofEpochMilli(ms).atZone(ZoneId.of("UTC")).toLocalDate()
            fromMillis = LocalDateTime.of(newDate, oldTime).atZone(zone).toInstant().toEpochMilli()
          }
          pickFromDate = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { pickFromDate = false }) { Text("Cancel") } },
    ) { DatePicker(state = dp) }
  }
  if (pickFromTime) {
    val t = Instant.ofEpochMilli(fromMillis).atZone(zone).toLocalTime()
    val tp = rememberTimePickerState(initialHour = t.hour, initialMinute = t.minute)
    AlertDialog(
      onDismissRequest = { pickFromTime = false },
      title = { Text("From time") },
      text = { TimePicker(state = tp) },
      confirmButton = {
        TextButton(onClick = {
          val d = Instant.ofEpochMilli(fromMillis).atZone(zone).toLocalDate()
          fromMillis = LocalDateTime.of(d, LocalTime.of(tp.hour, tp.minute)).atZone(zone).toInstant().toEpochMilli()
          pickFromTime = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { pickFromTime = false }) { Text("Cancel") } },
    )
  }
  if (pickToDate) {
    val dp = rememberDatePickerState(initialSelectedDateMillis = toMillis)
    DatePickerDialog(
      onDismissRequest = { pickToDate = false },
      confirmButton = {
        TextButton(onClick = {
          dp.selectedDateMillis?.let { ms ->
            val oldTime = Instant.ofEpochMilli(toMillis).atZone(zone).toLocalTime()
            val newDate = Instant.ofEpochMilli(ms).atZone(ZoneId.of("UTC")).toLocalDate()
            toMillis = LocalDateTime.of(newDate, oldTime).atZone(zone).toInstant().toEpochMilli()
          }
          pickToDate = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { pickToDate = false }) { Text("Cancel") } },
    ) { DatePicker(state = dp) }
  }
  if (pickToTime) {
    val t = Instant.ofEpochMilli(toMillis).atZone(zone).toLocalTime()
    val tp = rememberTimePickerState(initialHour = t.hour, initialMinute = t.minute)
    AlertDialog(
      onDismissRequest = { pickToTime = false },
      title = { Text("To time") },
      text = { TimePicker(state = tp) },
      confirmButton = {
        TextButton(onClick = {
          val d = Instant.ofEpochMilli(toMillis).atZone(zone).toLocalDate()
          toMillis = LocalDateTime.of(d, LocalTime.of(tp.hour, tp.minute, 59)).atZone(zone).toInstant().toEpochMilli()
          pickToTime = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { pickToTime = false }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun RangeDateTimeBox(
  label: String,
  display: String,
  onPickDate: () -> Unit,
  onPickTime: () -> Unit,
  tagPrefix: String,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
        .clickable { onPickDate() }
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(display, style = MaterialTheme.typography.bodyMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(
          imageVector = Icons.Default.CalendarMonth,
          contentDescription = "Pick date for $label",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.clickable { onPickDate() }.testTag("${tagPrefix}_date"),
        )
        Icon(
          imageVector = Icons.Default.Schedule,
          contentDescription = "Pick time for $label",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.clickable { onPickTime() }.testTag("${tagPrefix}_time"),
        )
      }
    }
  }
}

@Composable
fun CsvImportPreviewDialog(
  preview: CsvImportPreview,
  onDismiss: () -> Unit,
  onConfirmImport: (skipDuplicates: Boolean, replaceExisting: Boolean) -> Unit,
) {
  var replaceExisting by remember(preview) { mutableStateOf(false) }
  var skipDuplicates by remember(preview) { mutableStateOf(true) }
  val importCount = if (replaceExisting || !skipDuplicates) preview.totalValidCount else preview.newCount

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Import CSV Transactions") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "File: ${preview.fileName}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "${preview.totalValidCount} valid ${if (preview.totalValidCount == 1) "entry" else "entries"} parsed across ${preview.totalDataRows} rows.",
          style = MaterialTheme.typography.bodyMedium,
          color = ElectricMint,
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Import mode",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          )
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .clickable { replaceExisting = false }
              .padding(vertical = 4.dp)
              .testTag("csv_import_mode_update"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(selected = !replaceExisting, onClick = { replaceExisting = false })
            Column {
              Text("Update", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
              Text(
                text = "Add uploaded entries without removing existing entries",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .clickable { replaceExisting = true }
              .padding(vertical = 4.dp)
              .testTag("csv_import_mode_replace"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(selected = replaceExisting, onClick = { replaceExisting = true })
            Column {
              Text("Replace", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
              Text(
                text = "Remove all existing entries first, then add uploaded entries",
                style = MaterialTheme.typography.labelSmall,
                color = CoralCrimson,
              )
            }
          }
        }

        if (!replaceExisting && preview.duplicateCount > 0) {
          Row(
            modifier = Modifier.fillMaxWidth().clickable { skipDuplicates = !skipDuplicates },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(checked = skipDuplicates, onCheckedChange = { skipDuplicates = it })
            Text(
              text = "Skip ${preview.duplicateCount} matching duplicate(s)",
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
        val autoCreated = buildList {
          if (preview.newAccountNames.isNotEmpty()) {
            add("Accounts: ${preview.newAccountNames.joinToString(", ")}")
          }
          if (preview.newPeopleNames.isNotEmpty()) {
            add("Entities: ${preview.newPeopleNames.joinToString(", ")}")
          }
          if (preview.newCategorySpecs.isNotEmpty()) {
            add("Categories: ${preview.newCategorySpecs.joinToString(", ") { "${it.first} (${it.second.label})" }}")
          }
          if (preview.newSubCategoryLabels.isNotEmpty()) {
            add("Sub-categories: ${preview.newSubCategoryLabels.take(6).joinToString(", ")}${if (preview.newSubCategoryLabels.size > 6) "…" else ""}")
          }
        }
        if (autoCreated.isNotEmpty()) {
          Text(
            text = "New items that will be added automatically:\n" + autoCreated.joinToString("\n"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (preview.rowErrors.isNotEmpty()) {
          Text(
            text = "${preview.rowErrors.size} row(s) skipped due to formatting issues:\n" +
              preview.rowErrors.take(3).joinToString("\n"),
            style = MaterialTheme.typography.bodySmall,
            color = WarmAmber,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirmImport(skipDuplicates, replaceExisting) },
        enabled = importCount > 0,
        modifier = Modifier.testTag("csv_import_confirm_button"),
      ) {
        Text(
          if (replaceExisting) "Replace with $importCount"
          else "Update (+$importCount)",
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
