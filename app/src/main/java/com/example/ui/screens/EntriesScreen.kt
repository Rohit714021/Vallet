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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ui.theme.ElectricMint
import com.example.ui.viewmodel.TrackerUiState
import com.example.ui.viewmodel.TrackerViewModel
import java.text.SimpleDateFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter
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

  val availableMonths = remember(snapshot.transactions) {
    snapshot.transactions.map { LedgerEngine.yearMonthOf(it.timestamp) }
      .distinct()
      .sortedDescending()
  }

  val filteredRows = remember(snapshot, filter) {
    val q = filter.query.trim().lowercase()
    snapshot.transactions.filter { tx ->
      if (filter.monthFilter != null && LedgerEngine.yearMonthOf(tx.timestamp) != filter.monthFilter) {
        return@filter false
      }
      if (filter.importantOnly && !tx.important) return@filter false
      if (filter.accountId != null && tx.fromAccountId != filter.accountId && tx.toAccountId != filter.accountId) {
        return@filter false
      }
      if (q.isNotEmpty()) {
        val sub = snapshot.subCategoryMap[tx.subCategoryId]
        val cat = sub?.let { snapshot.categoryMap[it.categoryId] }
        val person = snapshot.personMap[tx.personId]
        val haystack = listOfNotNull(tx.note, sub?.name, cat?.name, person?.name).joinToString(" ").lowercase()
        if (!haystack.contains(q)) return@filter false
      }
      true
    }
  }

  val dateLabelFmt = remember { SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault()) }
  val monthFmt = remember { DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault()) }

  var monthExpanded by remember { mutableStateOf(false) }
  var accountExpanded by remember { mutableStateOf(false) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      contentPadding = PaddingValues(14.dp, 12.dp, 14.dp, 96.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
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
          modifier = Modifier.fillMaxWidth(),
        )
      }

      item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ExposedDropdownMenuBox(
            expanded = monthExpanded,
            onExpandedChange = { monthExpanded = !monthExpanded },
            modifier = Modifier.weight(1f),
          ) {
            OutlinedTextField(
              value = filter.monthFilter?.format(monthFmt) ?: "All months",
              onValueChange = {},
              readOnly = true,
              singleLine = true,
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = monthExpanded) },
              shape = RoundedCornerShape(10.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
              ),
              modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = monthExpanded, onDismissRequest = { monthExpanded = false }) {
              DropdownMenuItem(
                text = { Text("All months") },
                onClick = {
                  vm.updateEntriesFilter { it.copy(monthFilter = null) }
                  monthExpanded = false
                },
              )
              availableMonths.forEach { ym ->
                DropdownMenuItem(
                  text = { Text(ym.format(monthFmt)) },
                  onClick = {
                    vm.updateEntriesFilter { it.copy(monthFilter = ym) }
                    monthExpanded = false
                  },
                )
              }
            }
          }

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
              modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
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
        }
      }

      item {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { vm.updateEntriesFilter { it.copy(importantOnly = !it.importantOnly) } },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = filter.importantOnly,
            onCheckedChange = { checked -> vm.updateEntriesFilter { it.copy(importantOnly = checked) } },
          )
          Text("Important only", style = MaterialTheme.typography.bodyMedium)
        }
      }

      if (filteredRows.isEmpty()) {
        item {
          EmptyTrackerState(
            icon = Icons.AutoMirrored.Filled.ReceiptLong,
            title = "No entries match",
            subtitle = "Tap + or switch to Add to record your first entry.",
          )
        }
      } else {
        item {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          ) {
            Column {
              filteredRows.forEachIndexed { idx, tx ->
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
                  tx.fromAccountId == null && tx.toAccountId == null -> ""
                  tx.toAccountId != null -> "+"
                  else -> "−"
                }
                val personName = snapshot.personMap[tx.personId]?.name ?: ""
                val splits = SplitCodec.decode(tx.splitJson)
                val splitTag = if (splits.isNotEmpty()) " · split ${splits.size}" else ""
                val title = (if (tx.important) "★ " else "") + tx.note.ifBlank { sub?.name ?: "Entry" }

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
                      text = "${dateLabelFmt.format(Date(tx.timestamp))} · $personName$splitTag",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = "$sign${CurrencyFormatter.formatPaise(tx.amountPaise, state.settings.currency)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (sign == "+") ElectricMint else MaterialTheme.colorScheme.onSurface,
                  )
                }
                if (idx < filteredRows.lastIndex) {
                  HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }
              }
            }
          }
        }
      }
    }
  }
}
