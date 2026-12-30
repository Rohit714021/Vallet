package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CategoryType
import com.example.data.local.SplitCodec
import com.example.data.local.TransactionEntity
import com.example.data.prefs.CurrencyFormatter
import com.example.domain.LedgerEngine
import com.example.ui.components.EmojiAvatar
import com.example.ui.components.EmptyTrackerState
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.categoryTypeColor
import com.example.ui.viewmodel.TrackerUiState
import com.example.ui.viewmodel.TrackerViewModel
import com.example.ui.viewmodel.filterEntries
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntriesScreen(
  state: TrackerUiState,
  vm: TrackerViewModel,
  onOpenEditEntry: (TransactionEntity) -> Unit,
  modifier: Modifier = Modifier,
) {
  val snapshot = state.snapshot
  val filter = state.entriesFilter

  val filteredRows = remember(snapshot, filter) {
    filterEntries(snapshot, filter)
  }

  val dateLabelFmt = remember { SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault()) }
  val rangeDateFmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

  var accountExpanded by remember { mutableStateOf(false) }
  var categoryExpanded by remember { mutableStateOf(false) }
  var subCategoryExpanded by remember { mutableStateOf(false) }
  var pickingDateTarget by remember { mutableStateOf<String?>(null) } // "from" or "to"
  var pickingTimeTarget by remember { mutableStateOf<String?>(null) } // "from" or "to"

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 96.dp),
      verticalArrangement = Arrangement.Top,
    ) {
      item {
        OutlinedTextField(
          value = filter.query,
          onValueChange = { q -> vm.updateEntriesFilter { it.copy(query = q) } },
          placeholder = { Text("Search") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
          singleLine = true,
          shape = RoundedCornerShape(10.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
          ),
          modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("entries_search_input"),
        )
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DateRangeFilterButton(
            label = "From date",
            dateText = filter.fromDateMillis?.let { rangeDateFmt.format(Date(it)) },
            onClick = { pickingDateTarget = "from" },
            onPickTime = { pickingTimeTarget = "from" },
            onClear = { vm.updateEntriesFilter { it.copy(fromDateMillis = null) } },
            modifier = Modifier.weight(1f).testTag("entries_from_date"),
          )
          DateRangeFilterButton(
            label = "To date",
            dateText = filter.toDateMillis?.let { rangeDateFmt.format(Date(it)) },
            onClick = { pickingDateTarget = "to" },
            onPickTime = { pickingTimeTarget = "to" },
            onClear = { vm.updateEntriesFilter { it.copy(toDateMillis = null) } },
            modifier = Modifier.weight(1f).testTag("entries_to_date"),
          )
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ExposedDropdownMenuBox(
            expanded = accountExpanded,
            onExpandedChange = { accountExpanded = !accountExpanded },
            modifier = Modifier.weight(1f),
          ) {
            val selectedAcc = filter.accountId?.let { snapshot.accountMap[it] }
            OutlinedTextField(
              value = selectedAcc?.let { "${it.icon} ${it.name}" } ?: "All accounts",
              onValueChange = {},
              readOnly = true,
              singleLine = true,
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountExpanded) },
              shape = RoundedCornerShape(10.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
              ),
              modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = accountExpanded, onDismissRequest = { accountExpanded = false }) {
              DropdownMenuItem(
                text = { Text("All accounts") },
                onClick = {
                  vm.updateEntriesFilter { it.copy(accountId = null) }
                  accountExpanded = false
                },
              )
              snapshot.accounts.forEach { acc ->
                DropdownMenuItem(
                  text = { Text("${acc.icon} ${acc.name}") },
                  onClick = {
                    vm.updateEntriesFilter { it.copy(accountId = acc.id) }
                    accountExpanded = false
                  },
                )
              }
            }
          }

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (filter.importantOnly) WarmAmber.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
              1.dp,
              if (filter.importantOnly) WarmAmber else MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable { vm.updateEntriesFilter { it.copy(importantOnly = !it.importantOnly) } }
              .testTag("entries_starred_filter"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector = if (filter.importantOnly) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = "Filter starred entries",
                tint = if (filter.importantOnly) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Starred",
                style = MaterialTheme.typography.bodyMedium,
                color = if (filter.importantOnly) WarmAmber else MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }

      item {
        val sortedCats = remember(snapshot.categories) {
          snapshot.categories.sortedBy { it.sortOrder }
        }
        val filteredSubOptions = remember(snapshot.subCategories, snapshot.categoryMap, filter.categoryId) {
          snapshot.subCategories
            .filter { filter.categoryId == null || it.categoryId == filter.categoryId }
            .sortedWith(
              compareBy<com.example.data.local.SubCategoryEntity> {
                snapshot.categoryMap[it.categoryId]?.sortOrder ?: Int.MAX_VALUE
              }.thenBy { it.sortOrder },
            )
        }
        Row(
          modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ExposedDropdownMenuBox(
            expanded = categoryExpanded,
            onExpandedChange = { categoryExpanded = !categoryExpanded },
            modifier = Modifier.weight(1f).testTag("entries_category_filter"),
          ) {
            val selectedCat = filter.categoryId?.let { snapshot.categoryMap[it] }
            OutlinedTextField(
              value = selectedCat?.let { "${it.icon} ${it.name}" } ?: "All categories",
              onValueChange = {},
              readOnly = true,
              singleLine = true,
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
              shape = RoundedCornerShape(10.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
              ),
              modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = categoryExpanded, onDismissRequest = { categoryExpanded = false }) {
              DropdownMenuItem(
                text = { Text("All categories") },
                onClick = {
                  vm.updateEntriesFilter { it.copy(categoryId = null) }
                  categoryExpanded = false
                },
              )
              sortedCats.forEach { cat ->
                DropdownMenuItem(
                  text = { Text("${cat.icon} ${cat.name}") },
                  onClick = {
                    vm.updateEntriesFilter { cur ->
                      val currentSub = cur.subCategoryId?.let { snapshot.subCategoryMap[it] }
                      cur.copy(
                        categoryId = cat.id,
                        subCategoryId = if (currentSub?.categoryId == cat.id) cur.subCategoryId else null,
                      )
                    }
                    categoryExpanded = false
                  },
                )
              }
            }
          }

          ExposedDropdownMenuBox(
            expanded = subCategoryExpanded,
            onExpandedChange = { subCategoryExpanded = !subCategoryExpanded },
            modifier = Modifier.weight(1f).testTag("entries_subcategory_filter"),
          ) {
            val selectedSub = filter.subCategoryId?.let { snapshot.subCategoryMap[it] }
            OutlinedTextField(
              value = selectedSub?.let { "${it.icon} ${it.name}" } ?: "All sub categories",
              onValueChange = {},
              readOnly = true,
              singleLine = true,
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = subCategoryExpanded) },
              shape = RoundedCornerShape(10.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
              ),
              modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = subCategoryExpanded, onDismissRequest = { subCategoryExpanded = false }) {
              DropdownMenuItem(
                text = { Text("All sub categories") },
                onClick = {
                  vm.updateEntriesFilter { it.copy(subCategoryId = null) }
                  subCategoryExpanded = false
                },
              )
              filteredSubOptions.forEach { sub ->
                val parentCat = snapshot.categoryMap[sub.categoryId]
                val labelText = if (filter.categoryId == null && parentCat != null) {
                  "${parentCat.name} › ${sub.icon} ${sub.name}"
                } else {
                  "${sub.icon} ${sub.name}"
                }
                DropdownMenuItem(
                  text = { Text(labelText) },
                  onClick = {
                    vm.updateEntriesFilter { cur -> cur.copy(subCategoryId = sub.id) }
                    subCategoryExpanded = false
                  },
                )
              }
            }
          }
        }
      }

      if (filteredRows.isEmpty()) {
        item {
          EmptyTrackerState(
            icon = Icons.AutoMirrored.Filled.ReceiptLong,
            title = "No entries match",
            subtitle = "Tap + at the bottom right to record an entry.",
          )
        }
      } else {
        itemsIndexed(
          items = filteredRows,
          key = { _, tx -> tx.id },
        ) { idx, tx ->
          val sub = snapshot.subCategoryMap[tx.subCategoryId]
          val cat = sub?.let { snapshot.categoryMap[it.categoryId] }
          val fromAcc = tx.fromAccountId?.let { snapshot.accountMap[it] }
          val toAcc = tx.toAccountId?.let { snapshot.accountMap[it] }
          val wayText = when {
            fromAcc != null && toAcc != null -> "${fromAcc.icon} ${fromAcc.name} → ${toAcc.icon} ${toAcc.name}"
            fromAcc != null -> "from ${fromAcc.icon} ${fromAcc.name}"
            toAcc != null -> "to ${toAcc.icon} ${toAcc.name}"
            else -> "no account"
          }
          val sign = when {
            cat?.type == CategoryType.TRANSFER -> ""
            cat?.type == CategoryType.INVESTMENT -> when {
              LedgerEngine.isInvestmentWithdrawal(snapshot, tx) -> "+"
              tx.fromAccountId != null && tx.toAccountId != null -> ""
              else -> "−"
            }
            tx.fromAccountId == null && tx.toAccountId == null -> ""
            tx.toAccountId != null -> "+"
            else -> "−"
          }
          val personName = snapshot.personMap[tx.personId]?.name ?: ""
          val splits = remember(tx.splitJson) { SplitCodec.decode(tx.splitJson) }
          val splitTag = if (splits.isNotEmpty()) " · split ${splits.size}" else ""
          val autoTag = if (tx.recurringRuleId != null) " · ↻ Auto" else ""
          val linkedTag = remember(tx.linkedAssetId, tx.linkedLoanId, tx.linkedInsuranceId, tx.transactionNature, snapshot) {
            when {
              tx.linkedAssetId != null -> {
                val a = snapshot.investmentAssetMap[tx.linkedAssetId]
                val n = tx.transactionNature?.label?.let { " ($it)" } ?: ""
                a?.let { " · ${it.sectorType.icon} ${it.name}$n" } ?: ""
              }
              tx.linkedLoanId != null -> {
                val l = snapshot.loanAccountMap[tx.linkedLoanId]
                val n = tx.transactionNature?.label?.let { " ($it)" } ?: ""
                l?.let { " · ${it.loanType.icon} ${it.name}$n" } ?: ""
              }
              tx.linkedInsuranceId != null -> {
                val p = snapshot.insurancePolicyMap[tx.linkedInsuranceId]
                p?.let { " · ${it.insuranceType.icon} ${it.policyName}" } ?: ""
              }
              else -> ""
            }
          }
          val title = (if (tx.important) "★ " else "") + tx.note.ifBlank { sub?.name ?: "Entry" }

          Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = when {
              filteredRows.size == 1 -> RoundedCornerShape(12.dp)
              idx == 0 -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
              idx == filteredRows.lastIndex -> RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
              else -> RoundedCornerShape(0.dp)
            },
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenEditEntry(tx) }
                .padding(horizontal = 10.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              EmojiAvatar(emoji = sub?.icon ?: cat?.icon ?: "•")
              Spacer(Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = title,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${cat?.name ?: ""} › ${sub?.name ?: ""} · $wayText",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${dateLabelFmt.format(Date(tx.timestamp))} · $personName$splitTag$autoTag$linkedTag",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Spacer(Modifier.width(8.dp))
              val amountColor = categoryTypeColor(cat?.type) ?: MaterialTheme.colorScheme.onSurface
              Text(
                text = "$sign${CurrencyFormatter.formatPaise(tx.amountPaise, state.settings.currency)}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = amountColor,
              )
            }
          }
        }
      }
    }
  }

  pickingDateTarget?.let { target ->
    val initial = if (target == "from") filter.fromDateMillis else filter.toDateMillis
    val datePickerState = rememberDatePickerState(
      initialSelectedDateMillis = initial ?: System.currentTimeMillis(),
    )
    DatePickerDialog(
      onDismissRequest = { pickingDateTarget = null },
      confirmButton = {
        TextButton(onClick = {
          datePickerState.selectedDateMillis?.let { pickedUtcMillis ->
            val zone = ZoneId.systemDefault()
            val localDate = Instant.ofEpochMilli(pickedUtcMillis).atZone(ZoneId.of("UTC")).toLocalDate()
            val existingTime = initial?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() }
            val localMillis = if (target == "from") {
              val t = existingTime ?: LocalTime.of(0, 0)
              LocalDateTime.of(localDate, t).atZone(zone).toInstant().toEpochMilli()
            } else {
              val t = existingTime ?: LocalTime.of(23, 59)
              LocalDateTime.of(localDate, LocalTime.of(t.hour, t.minute, 59, 999_000_000))
                .atZone(zone).toInstant().toEpochMilli()
            }
            vm.updateEntriesFilter { cur ->
              if (target == "from") cur.copy(fromDateMillis = localMillis)
              else cur.copy(toDateMillis = localMillis)
            }
            pickingDateTarget = null
            pickingTimeTarget = target
          } ?: run { pickingDateTarget = null }
        }) { Text("Next: Time") }
      },
      dismissButton = {
        TextButton(onClick = { pickingDateTarget = null }) { Text("Cancel") }
      },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  pickingTimeTarget?.let { target ->
    val zone = ZoneId.systemDefault()
    val currentMillis = (if (target == "from") filter.fromDateMillis else filter.toDateMillis)
      ?: System.currentTimeMillis()
    val zdt = Instant.ofEpochMilli(currentMillis).atZone(zone)
    val defaultHour = if (target == "from") 0 else 23
    val defaultMinute = if (target == "from") 0 else 59
    val initialTime = if ((if (target == "from") filter.fromDateMillis else filter.toDateMillis) != null) {
      zdt.toLocalTime()
    } else {
      LocalTime.of(defaultHour, defaultMinute)
    }
    val timeState = rememberTimePickerState(
      initialHour = initialTime.hour,
      initialMinute = initialTime.minute,
    )
    val localDate = if ((if (target == "from") filter.fromDateMillis else filter.toDateMillis) != null) {
      zdt.toLocalDate()
    } else {
      LocalDate.now(zone)
    }

    AlertDialog(
      onDismissRequest = { pickingTimeTarget = null },
      title = { Text(if (target == "from") "From time (default 00:00)" else "To time (default 23:59)") },
      text = { TimePicker(state = timeState) },
      confirmButton = {
        TextButton(onClick = {
          val updatedMillis = if (target == "from") {
            LocalDateTime.of(localDate, LocalTime.of(timeState.hour, timeState.minute, 0))
              .atZone(zone).toInstant().toEpochMilli()
          } else {
            LocalDateTime.of(localDate, LocalTime.of(timeState.hour, timeState.minute, 59, 999_000_000))
              .atZone(zone).toInstant().toEpochMilli()
          }
          vm.updateEntriesFilter { cur ->
            if (target == "from") cur.copy(fromDateMillis = updatedMillis)
            else cur.copy(toDateMillis = updatedMillis)
          }
          pickingTimeTarget = null
        }) { Text("Apply") }
      },
      dismissButton = {
        Row {
          TextButton(onClick = {
            val defaultMillis = if (target == "from") {
              LocalDateTime.of(localDate, LocalTime.of(0, 0, 0))
                .atZone(zone).toInstant().toEpochMilli()
            } else {
              LocalDateTime.of(localDate, LocalTime.of(23, 59, 59, 999_000_000))
                .atZone(zone).toInstant().toEpochMilli()
            }
            vm.updateEntriesFilter { cur ->
              if (target == "from") cur.copy(fromDateMillis = defaultMillis)
              else cur.copy(toDateMillis = defaultMillis)
            }
            pickingTimeTarget = null
          }) { Text(if (target == "from") "00:00" else "23:59") }
          TextButton(onClick = { pickingTimeTarget = null }) { Text("Cancel") }
        }
      },
    )
  }
}

@Composable
private fun DateRangeFilterButton(
  label: String,
  dateText: String?,
  onClick: () -> Unit,
  onPickTime: () -> Unit,
  onClear: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(
      1.dp,
      if (dateText != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
    ),
    modifier = modifier
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = dateText ?: "Any",
          style = MaterialTheme.typography.bodySmall.copy(
            fontWeight = if (dateText != null) FontWeight.SemiBold else FontWeight.Normal,
          ),
          color = if (dateText != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (dateText != null) {
        IconButton(
          onClick = onPickTime,
          modifier = Modifier.size(34.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = "Edit $label time",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
        }
        IconButton(
          onClick = onClear,
          modifier = Modifier.size(34.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Clear $label",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
        }
      } else {
        Icon(
          imageVector = Icons.Default.CalendarMonth,
          contentDescription = "Pick $label",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(end = 6.dp).size(18.dp),
        )
      }
    }
  }
}
