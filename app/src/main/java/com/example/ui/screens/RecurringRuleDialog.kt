package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import com.example.data.local.CategoryType
import com.example.data.local.RecurrenceFrequency
import com.example.data.local.RecurringRuleEntity
import com.example.data.prefs.CurrencyFormatter
import com.example.domain.VaultSnapshot
import com.example.ui.theme.CoralCrimson
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecurringRuleEditorDialog(
  existing: RecurringRuleEntity?,
  snapshot: VaultSnapshot,
  currencySymbol: String,
  onDismiss: () -> Unit,
  onSave: (RecurringRuleEntity) -> Unit,
  onDelete: (() -> Unit)?,
) {
  val eligibleCats = remember(snapshot.categories) {
    snapshot.categories.filter { it.type != CategoryType.LOAN }
  }
  val eligibleSubs = remember(snapshot.subCategories, eligibleCats) {
    val allowedCatIds = eligibleCats.map { it.id }.toSet()
    snapshot.subCategories.filter { it.categoryId in allowedCatIds }
  }
  val liveAccounts = remember(snapshot.accounts, existing) {
    snapshot.accounts.filter {
      !it.archived || it.id == existing?.fromAccountId || it.id == existing?.toAccountId
    }
  }
  val defaultSub = remember(existing, eligibleSubs) {
    existing?.subCategoryId?.let { snapshot.subCategoryMap[it] } ?: eligibleSubs.firstOrNull()
  }
  val defaultAccount = remember(existing, liveAccounts) {
    existing?.fromAccountId ?: existing?.toAccountId ?: liveAccounts.firstOrNull()?.id
  }

  var selectedSubId by remember(existing?.id) { mutableStateOf(defaultSub?.id) }
  val selectedSub = selectedSubId?.let { snapshot.subCategoryMap[it] }
  val selectedCat = selectedSub?.let { snapshot.categoryMap[it.categoryId] }
  val txType = selectedCat?.type ?: CategoryType.EXPENSE

  var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
  var amountText by remember(existing?.id) {
    mutableStateOf(existing?.let { CurrencyFormatter.paiseToInputString(it.amountPaise) } ?: "")
  }
  var frequency by remember(existing?.id) { mutableStateOf(existing?.frequency ?: RecurrenceFrequency.MONTHLY) }
  var primaryAccountId by remember(existing?.id) { mutableStateOf(defaultAccount) }
  var toAccountId by remember(existing?.id) {
    mutableStateOf(
      existing?.toAccountId ?: liveAccounts.firstOrNull { it.id != defaultAccount }?.id,
    )
  }
  var personId by remember(existing?.id) {
    mutableStateOf(existing?.personId ?: snapshot.selfPerson?.id ?: snapshot.persons.firstOrNull()?.id)
  }
  var note by remember(existing?.id) { mutableStateOf(existing?.note ?: "") }
  var important by remember(existing?.id) { mutableStateOf(existing?.important ?: false) }
  var isActive by remember(existing?.id) { mutableStateOf(existing?.isActive ?: true) }
  var nextDueMillis by remember(existing?.id) {
    mutableLongStateOf(existing?.nextDueTimestamp ?: System.currentTimeMillis())
  }
  var hasEndDate by remember(existing?.id) { mutableStateOf(existing?.endTimestamp != null) }
  var endTimestampMillis by remember(existing?.id) {
    mutableLongStateOf(
      existing?.endTimestamp ?: LocalDateTime.now().plusYears(1).withHour(23).withMinute(59)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
    )
  }
  var isReminderOnly by remember(existing?.id) { mutableStateOf(existing?.isReminderOnly ?: false) }

  var subExpanded by remember { mutableStateOf(false) }
  var fromExpanded by remember { mutableStateOf(false) }
  var toExpanded by remember { mutableStateOf(false) }
  var personExpanded by remember { mutableStateOf(false) }
  var showDatePicker by remember { mutableStateOf(false) }
  var showTimePicker by remember { mutableStateOf(false) }
  var showEndDatePicker by remember { mutableStateOf(false) }
  var showEndTimePicker by remember { mutableStateOf(false) }

  val dateTimeFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing != null) "Edit recurring rule" else "New recurring rule") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it.take(80) },
          label = { Text("Rule name (optional, defaults to sub category)") },
          placeholder = { Text(selectedSub?.name ?: "House Rent / Salary") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Frequency",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            val freqChoices = remember(frequency) {
              val core = listOf(
                RecurrenceFrequency.DAILY,
                RecurrenceFrequency.MONTHLY,
                RecurrenceFrequency.QUARTERLY,
                RecurrenceFrequency.YEARLY,
              )
              if (frequency == RecurrenceFrequency.WEEKLY) RecurrenceFrequency.entries else core
            }
            freqChoices.forEach { freq ->
              FilterChip(
                selected = frequency == freq,
                onClick = { frequency = freq },
                label = { Text(freq.label) },
              )
            }
          }
        }

        ExposedDropdownMenuBox(
          expanded = subExpanded,
          onExpandedChange = { subExpanded = !subExpanded },
        ) {
          val subDisplay = if (selectedSub != null && selectedCat != null) {
            "${selectedSub.icon} ${selectedSub.name} (${selectedCat.type.label} · ${selectedCat.name})"
          } else {
            "Choose sub category"
          }
          OutlinedTextField(
            value = subDisplay,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("Category & sub category") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subExpanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(
            expanded = subExpanded,
            onDismissRequest = { subExpanded = false },
          ) {
            eligibleSubs.forEach { sub ->
              val cat = snapshot.categoryMap[sub.categoryId]
              DropdownMenuItem(
                text = {
                  Text(
                    text = "${sub.icon} ${sub.name} (${cat?.type?.label ?: ""} · ${cat?.name ?: ""})",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                onClick = {
                  selectedSubId = sub.id
                  subExpanded = false
                },
              )
            }
          }
        }

        val accLabel = when (txType) {
          CategoryType.INCOME -> "Receive in account"
          CategoryType.TRANSFER, CategoryType.INVESTMENT -> "From account"
          else -> "Pay from account"
        }
        ExposedDropdownMenuBox(
          expanded = fromExpanded,
          onExpandedChange = { fromExpanded = !fromExpanded },
        ) {
          val acc = primaryAccountId?.let { snapshot.accountMap[it] }
          OutlinedTextField(
            value = acc?.let { "${it.icon} ${it.name}" } ?: "Choose account",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(accLabel) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = fromExpanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(
            expanded = fromExpanded,
            onDismissRequest = { fromExpanded = false },
          ) {
            liveAccounts.forEach { accItem ->
              DropdownMenuItem(
                text = { Text("${accItem.icon} ${accItem.name}") },
                onClick = {
                  primaryAccountId = accItem.id
                  fromExpanded = false
                },
              )
            }
          }
        }

        if (txType == CategoryType.TRANSFER || txType == CategoryType.INVESTMENT) {
          ExposedDropdownMenuBox(
            expanded = toExpanded,
            onExpandedChange = { toExpanded = !toExpanded },
          ) {
            val dest = toAccountId?.let { snapshot.accountMap[it] }
            OutlinedTextField(
              value = dest?.let { "${it.icon} ${it.name}" } ?: "Choose destination account",
              onValueChange = {},
              readOnly = true,
              singleLine = true,
              label = { Text(if (txType == CategoryType.INVESTMENT) "To SIP / Investment account" else "To account") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = toExpanded) },
              modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(
              expanded = toExpanded,
              onDismissRequest = { toExpanded = false },
            ) {
              liveAccounts.forEach { accItem ->
                DropdownMenuItem(
                  text = { Text("${accItem.icon} ${accItem.name}") },
                  onClick = {
                    toAccountId = accItem.id
                    toExpanded = false
                  },
                )
              }
            }
          }
        }

        OutlinedTextField(
          value = amountText,
          onValueChange = { amountText = it },
          label = { Text("Amount ($currencySymbol)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Next due date & time",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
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
              text = dateTimeFmt.format(Date(nextDueMillis)),
              style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Icon(
                imageVector = Icons.Default.CalendarMonth,
                contentDescription = "Pick next due date",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { showDatePicker = true },
              )
              Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = "Pick next due time",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { showTimePicker = true },
              )
            }
          }
        }

        ExposedDropdownMenuBox(
          expanded = personExpanded,
          onExpandedChange = { personExpanded = !personExpanded },
        ) {
          val person = personId?.let { snapshot.personMap[it] }
          OutlinedTextField(
            value = person?.let { "${it.icon} ${it.name}" } ?: "Choose entity",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("Entity") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = personExpanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
          )
          ExposedDropdownMenu(
            expanded = personExpanded,
            onDismissRequest = { personExpanded = false },
          ) {
            snapshot.persons.forEach { p ->
              DropdownMenuItem(
                text = { Text("${p.icon} ${p.name}") },
                onClick = {
                  personId = p.id
                  personExpanded = false
                },
              )
            }
          }
        }

        OutlinedTextField(
          value = note,
          onValueChange = { note = it.take(200) },
          label = { Text("Description / note") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        Row(
          modifier = Modifier.fillMaxWidth().clickable { hasEndDate = !hasEndDate },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = hasEndDate, onCheckedChange = { hasEndDate = it })
          Text("Limit until end date & time", style = MaterialTheme.typography.bodySmall)
        }

        if (hasEndDate) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Until date & time",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                .clickable { showEndDatePicker = true }
                .padding(horizontal = 12.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = dateTimeFmt.format(Date(endTimestampMillis)),
                style = MaterialTheme.typography.bodyMedium,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                  imageVector = Icons.Default.CalendarMonth,
                  contentDescription = "Pick end date",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.clickable { showEndDatePicker = true },
                )
                Icon(
                  imageVector = Icons.Default.Schedule,
                  contentDescription = "Pick end time",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.clickable { showEndTimePicker = true },
                )
              }
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "When due",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
              selected = !isReminderOnly,
              onClick = { isReminderOnly = false },
              label = { Text("Auto-log entry") },
            )
            FilterChip(
              selected = isReminderOnly,
              onClick = { isReminderOnly = true },
              label = { Text("Reminder notification") },
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().clickable { important = !important },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = important, onCheckedChange = { important = it })
          Text("Mark entries as important", style = MaterialTheme.typography.bodySmall)
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Schedule active", style = MaterialTheme.typography.bodyMedium)
          Switch(checked = isActive, onCheckedChange = { isActive = it })
        }
      }
    },
    confirmButton = {
      val amountPaise = CurrencyFormatter.parseToPaise(amountText)
      val transferOk = (txType != CategoryType.TRANSFER && txType != CategoryType.INVESTMENT) ||
        (txType == CategoryType.INVESTMENT && primaryAccountId != toAccountId) ||
        (primaryAccountId != null && toAccountId != null && primaryAccountId != toAccountId)
      val valid = selectedSub != null &&
        (primaryAccountId != null || (txType == CategoryType.INVESTMENT && toAccountId != null)) &&
        personId != null &&
        amountPaise != null &&
        amountPaise > 0L &&
        transferOk

      Button(
        onClick = {
          val sub = selectedSub
          val pId = personId
          val amt = amountPaise
          if (sub != null && (primaryAccountId != null || toAccountId != null) && pId != null && amt != null && amt > 0L && transferOk) {
            val fromId = when (txType) {
              CategoryType.INCOME -> null
              else -> primaryAccountId
            }
            val toId = when (txType) {
              CategoryType.INCOME -> primaryAccountId
              CategoryType.TRANSFER, CategoryType.INVESTMENT -> toAccountId
              else -> null
            }
            onSave(
              RecurringRuleEntity(
                id = existing?.id ?: 0L,
                title = title.trim().ifBlank { sub.name },
                amountPaise = amt,
                subCategoryId = sub.id,
                fromAccountId = fromId,
                toAccountId = toId,
                personId = pId,
                important = important,
                note = note.trim(),
                frequency = frequency,
                nextDueTimestamp = nextDueMillis,
                lastRunTimestamp = existing?.lastRunTimestamp,
                isActive = isActive,
                endTimestamp = if (hasEndDate) maxOf(endTimestampMillis, nextDueMillis) else null,
                isReminderOnly = isReminderOnly,
              ),
            )
          }
        },
        enabled = valid,
      ) { Text("Save") }
    },
    dismissButton = {
      Row {
        if (existing != null && onDelete != null) {
          TextButton(
            onClick = onDelete,
            colors = ButtonDefaults.textButtonColors(contentColor = CoralCrimson),
          ) { Text("Delete") }
        }
        TextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )

  if (showDatePicker) {
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = nextDueMillis)
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(onClick = {
          datePickerState.selectedDateMillis?.let { pickedDate ->
            val zone = ZoneId.systemDefault()
            val oldTime = Instant.ofEpochMilli(nextDueMillis).atZone(zone).toLocalTime()
            val newDate = Instant.ofEpochMilli(pickedDate).atZone(ZoneId.of("UTC")).toLocalDate()
            nextDueMillis = LocalDateTime.of(newDate, oldTime).atZone(zone).toInstant().toEpochMilli()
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
    val currentTime = Instant.ofEpochMilli(nextDueMillis).atZone(zone).toLocalTime()
    val timeState = rememberTimePickerState(initialHour = currentTime.hour, initialMinute = currentTime.minute)
    AlertDialog(
      onDismissRequest = { showTimePicker = false },
      title = { Text("Select Time") },
      text = { TimePicker(state = timeState) },
      confirmButton = {
        TextButton(onClick = {
          val date = Instant.ofEpochMilli(nextDueMillis).atZone(zone).toLocalDate()
          nextDueMillis = LocalDateTime.of(date, LocalTime.of(timeState.hour, timeState.minute))
            .atZone(zone).toInstant().toEpochMilli()
          showTimePicker = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } },
    )
  }

  if (showEndDatePicker) {
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = endTimestampMillis)
    DatePickerDialog(
      onDismissRequest = { showEndDatePicker = false },
      confirmButton = {
        TextButton(onClick = {
          datePickerState.selectedDateMillis?.let { pickedDate ->
            val zone = ZoneId.systemDefault()
            val oldTime = Instant.ofEpochMilli(endTimestampMillis).atZone(zone).toLocalTime()
            val newDate = Instant.ofEpochMilli(pickedDate).atZone(ZoneId.of("UTC")).toLocalDate()
            endTimestampMillis = LocalDateTime.of(newDate, oldTime).atZone(zone).toInstant().toEpochMilli()
          }
          showEndDatePicker = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { showEndDatePicker = false }) { Text("Cancel") } },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  if (showEndTimePicker) {
    val zone = ZoneId.systemDefault()
    val currentTime = Instant.ofEpochMilli(endTimestampMillis).atZone(zone).toLocalTime()
    val timeState = rememberTimePickerState(initialHour = currentTime.hour, initialMinute = currentTime.minute)
    AlertDialog(
      onDismissRequest = { showEndTimePicker = false },
      title = { Text("Select End Time") },
      text = { TimePicker(state = timeState) },
      confirmButton = {
        TextButton(onClick = {
          val date = Instant.ofEpochMilli(endTimestampMillis).atZone(zone).toLocalDate()
          endTimestampMillis = LocalDateTime.of(date, LocalTime.of(timeState.hour, timeState.minute))
            .atZone(zone).toInstant().toEpochMilli()
          showEndTimePicker = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { showEndTimePicker = false }) { Text("Cancel") } },
    )
  }
}
