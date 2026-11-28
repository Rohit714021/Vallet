package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ObsidianVaultApp
import com.example.data.local.AccountEntity
import com.example.data.local.AccountKind
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryType
import com.example.data.local.LoanDirection
import com.example.data.local.NeedWantType
import com.example.data.local.PersonEntity
import com.example.data.local.SplitCodec
import com.example.data.local.SplitShare
import com.example.data.local.SubCategoryEntity
import com.example.data.local.TransactionEntity
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.data.prefs.VaultPreferences
import com.example.data.prefs.VaultSettingsState
import com.example.data.local.VaultRepository
import com.example.data.security.BackupResult
import com.example.data.security.RestoreResult
import com.example.domain.BudgetAlertLevel
import com.example.domain.BudgetEngine
import com.example.domain.LedgerEngine
import com.example.domain.VaultSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth

data class SplitShareDraft(
  val personId: Long? = null,
  val amountInput: String = "",
  val manual: Boolean = false,
)

data class EntryDraft(
  val editingId: Long? = null,
  val timestampMillis: Long = System.currentTimeMillis(),
  val selfTransfer: Boolean = false,
  val accountId: Long? = null,
  val externalAccountSelected: Boolean = false,
  val toAccountId: Long? = null,
  val categoryId: Long? = null,
  val subCategoryId: Long? = null,
  val direction: LoanDirection = LoanDirection.GIVE,
  val loanPersonId: Long? = null,
  val important: Boolean = false,
  val amountInput: String = "",
  val note: String = "",
  val personId: Long? = null,
  val splitEnabled: Boolean = false,
  val shares: List<SplitShareDraft> = emptyList(),
  val initialized: Boolean = false,
)

data class EntriesFilterState(
  val query: String = "",
  val monthFilter: YearMonth? = null,
  val accountId: Long? = null,
  val importantOnly: Boolean = false,
)

enum class MoneySubTab(val label: String) {
  ACCOUNTS("Accounts"),
  PEOPLE("People"),
  NET_WORTH("Net worth"),
}

data class BudgetWarningBanner(
  val label: String,
  val level: BudgetAlertLevel,
  val actualPaise: Long,
  val budgetPaise: Long,
)

data class TrackerUiState(
  val snapshot: VaultSnapshot = VaultSnapshot(),
  val settings: VaultSettingsState = VaultSettingsState(),
  val draft: EntryDraft = EntryDraft(),
  val entriesFilter: EntriesFilterState = EntriesFilterState(),
  val dashboardMonth: YearMonth = YearMonth.now(),
  val moneySubTab: MoneySubTab = MoneySubTab.ACCOUNTS,
  val toastMessage: String? = null,
)

class TrackerViewModel(
  private val repository: VaultRepository,
  private val preferences: VaultPreferences,
) : ViewModel() {

  private val draftFlow = MutableStateFlow(EntryDraft())
  private val entriesFilterFlow = MutableStateFlow(EntriesFilterState())
  private val dashboardMonthFlow = MutableStateFlow(YearMonth.now())
  private val moneySubTabFlow = MutableStateFlow(MoneySubTab.ACCOUNTS)
  private val toastFlow = MutableStateFlow<String?>(null)

  val uiState: StateFlow<TrackerUiState> = combine(
    repository.snapshotFlow,
    preferences.settingsFlow,
    draftFlow,
    entriesFilterFlow,
    dashboardMonthFlow,
    moneySubTabFlow,
    toastFlow,
  ) { values ->
    val snapshot = values[0] as VaultSnapshot
    val settings = values[1] as VaultSettingsState
    val rawDraft = values[2] as EntryDraft
    val filter = values[3] as EntriesFilterState
    val month = values[4] as YearMonth
    val moneyTab = values[5] as MoneySubTab
    val toast = values[6] as String?

    val hydratedDraft = if (!rawDraft.initialized && snapshot.persons.isNotEmpty()) {
      freshDraft(snapshot, settings)
    } else {
      rawDraft
    }

    TrackerUiState(
      snapshot = snapshot,
      settings = settings,
      draft = hydratedDraft,
      entriesFilter = filter,
      dashboardMonth = month,
      moneySubTab = moneyTab,
      toastMessage = toast,
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = TrackerUiState(),
  )

  private fun freshDraft(snapshot: VaultSnapshot, settings: VaultSettingsState): EntryDraft {
    val meId = snapshot.selfPerson?.id
    val liveAccounts = snapshot.accounts.filter { !it.archived }
    val defaultAcc = liveAccounts.firstOrNull { it.id == settings.lastAccountId }
      ?: liveAccounts.firstOrNull { it.ownerPersonId == meId }
      ?: liveAccounts.firstOrNull()
    return EntryDraft(
      timestampMillis = System.currentTimeMillis(),
      accountId = defaultAcc?.id,
      personId = meId,
      important = false,
      initialized = true,
    )
  }

  fun resetDraftToFresh() {
    val state = uiState.value
    draftFlow.value = freshDraft(state.snapshot, state.settings)
  }

  fun editTransaction(tx: TransactionEntity) {
    val snapshot = uiState.value.snapshot
    val sub = snapshot.subCategoryMap[tx.subCategoryId]
    val cat = sub?.let { snapshot.categoryMap[it.categoryId] }
    val type = cat?.type ?: CategoryType.EXPENSE
    val incoming = type == CategoryType.INCOME ||
      (type == CategoryType.INVESTMENT && tx.fromAccountId == null) ||
      (type == CategoryType.LOAN && tx.loanDirection == LoanDirection.GET)
    val mainAccId = if (incoming) tx.toAccountId else tx.fromAccountId
    val splitShares = SplitCodec.decode(tx.splitJson)

    draftFlow.value = EntryDraft(
      editingId = tx.id,
      timestampMillis = tx.timestamp,
      selfTransfer = type == CategoryType.TRANSFER,
      accountId = mainAccId,
      externalAccountSelected = mainAccId == null && type != CategoryType.TRANSFER,
      toAccountId = if (type == CategoryType.TRANSFER) tx.toAccountId else null,
      categoryId = sub?.categoryId,
      subCategoryId = tx.subCategoryId,
      direction = when (type) {
        CategoryType.INVESTMENT -> if (tx.fromAccountId != null) LoanDirection.GIVE else LoanDirection.GET
        CategoryType.LOAN -> tx.loanDirection ?: LoanDirection.GIVE
        else -> LoanDirection.GIVE
      },
      loanPersonId = tx.loanPersonId,
      important = tx.important,
      amountInput = CurrencyFormatter.paiseToInputString(tx.amountPaise),
      note = tx.note,
      personId = tx.personId,
      splitEnabled = splitShares.isNotEmpty(),
      shares = splitShares.map {
        SplitShareDraft(
          personId = it.personId,
          amountInput = CurrencyFormatter.paiseToInputString(it.amountPaise),
          manual = true,
        )
      },
      initialized = true,
    )
  }

  fun prefillSettlement(debtorId: Long, creditorId: Long, amountPaise: Long) {
    val snapshot = uiState.value.snapshot
    val meId = snapshot.selfPerson?.id ?: return
    val loanCat = snapshot.categories.firstOrNull { it.type == CategoryType.LOAN }
    val loanSub = loanCat?.let { cat -> snapshot.subCategories.firstOrNull { it.categoryId == cat.id } }
    if (loanSub == null) {
      showToast("Add a Loan sub category in Setup first.")
      return
    }
    val base = freshDraft(snapshot, uiState.value.settings)
    val amtText = CurrencyFormatter.paiseToInputString(amountPaise)
    draftFlow.value = when {
      creditorId == meId -> base.copy(
        categoryId = loanSub.categoryId,
        subCategoryId = loanSub.id,
        direction = LoanDirection.GET,
        loanPersonId = debtorId,
        amountInput = amtText,
        note = "Settlement",
      )
      debtorId == meId -> base.copy(
        categoryId = loanSub.categoryId,
        subCategoryId = loanSub.id,
        direction = LoanDirection.GIVE,
        loanPersonId = creditorId,
        amountInput = amtText,
        note = "Settlement",
      )
      else -> base.copy(
        categoryId = loanSub.categoryId,
        subCategoryId = loanSub.id,
        direction = LoanDirection.GIVE,
        loanPersonId = creditorId,
        personId = debtorId,
        accountId = null,
        externalAccountSelected = true,
        amountInput = amtText,
        note = "Settlement",
      )
    }
  }

  fun updateDraftTimestamp(millis: Long) {
    draftFlow.update { it.copy(timestampMillis = millis) }
  }

  fun toggleSelfTransfer(enabled: Boolean) {
    val snapshot = uiState.value.snapshot
    if (enabled) {
      val transferCat = snapshot.categories.firstOrNull { it.type == CategoryType.TRANSFER }
      if (transferCat == null) {
        showToast("Add a Self Transfer category in Setup first.")
        return
      }
      val transferSub = snapshot.subCategories.firstOrNull { it.categoryId == transferCat.id }
      draftFlow.update {
        it.copy(
          selfTransfer = true,
          categoryId = transferCat.id,
          subCategoryId = transferSub?.id,
          direction = LoanDirection.GIVE,
          externalAccountSelected = false,
          splitEnabled = false,
          shares = emptyList(),
        )
      }
    } else {
      draftFlow.update {
        it.copy(
          selfTransfer = false,
          categoryId = null,
          subCategoryId = null,
          toAccountId = null,
        )
      }
    }
  }

  fun selectAccount(accountId: Long?, isExternal: Boolean = false) {
    draftFlow.update { it.copy(accountId = accountId, externalAccountSelected = isExternal) }
  }

  fun selectToAccount(accountId: Long?) {
    draftFlow.update { it.copy(toAccountId = accountId) }
  }

  fun selectCategory(categoryId: Long?) {
    val snapshot = uiState.value.snapshot
    val cat = categoryId?.let { snapshot.categoryMap[it] }
    draftFlow.update {
      it.copy(
        categoryId = categoryId,
        subCategoryId = null,
        selfTransfer = cat?.type == CategoryType.TRANSFER,
        direction = LoanDirection.GIVE,
        loanPersonId = null,
        externalAccountSelected = if (cat?.type != CategoryType.EXPENSE && cat?.type != CategoryType.LOAN) false else it.externalAccountSelected,
      )
    }
  }

  fun selectSubCategory(subCategoryId: Long) {
    val snapshot = uiState.value.snapshot
    val sub = snapshot.subCategoryMap[subCategoryId] ?: return
    val cat = snapshot.categoryMap[sub.categoryId] ?: return
    draftFlow.update { current ->
      val directionChangedCat = current.categoryId != cat.id
      current.copy(
        categoryId = cat.id,
        subCategoryId = sub.id,
        selfTransfer = cat.type == CategoryType.TRANSFER,
        direction = if (directionChangedCat) LoanDirection.GIVE else current.direction,
        externalAccountSelected = if (cat.type != CategoryType.EXPENSE && cat.type != CategoryType.LOAN) false else current.externalAccountSelected,
      )
    }
  }

  fun setDirection(direction: LoanDirection) {
    draftFlow.update { it.copy(direction = direction) }
  }

  fun selectLoanPerson(personId: Long?) {
    draftFlow.update { it.copy(loanPersonId = personId) }
  }

  fun setImportant(important: Boolean) {
    draftFlow.update { it.copy(important = important) }
  }

  fun updateAmountInput(input: String) {
    draftFlow.update { current ->
      val next = current.copy(amountInput = input)
      if (next.splitEnabled && next.shares.isNotEmpty()) redistributeShares(next) else next
    }
  }

  fun updateNote(note: String) {
    draftFlow.update { it.copy(note = note.take(200)) }
  }

  fun appendEmojiToNote(emoji: String) {
    draftFlow.update {
      val candidate = it.note + emoji
      if (candidate.length <= 200) it.copy(note = candidate) else it
    }
  }

  fun selectPerson(personId: Long) {
    draftFlow.update { it.copy(personId = personId) }
  }

  fun toggleSplit(enabled: Boolean) {
    val meId = uiState.value.snapshot.selfPerson?.id
    draftFlow.update { current ->
      if (!enabled) {
        current.copy(splitEnabled = false)
      } else {
        val baseShares = if (current.shares.size >= 2) {
          current.shares
        } else {
          listOf(
            SplitShareDraft(personId = meId, amountInput = "", manual = false),
            SplitShareDraft(personId = null, amountInput = "", manual = false),
          )
        }
        redistributeShares(current.copy(splitEnabled = true, shares = baseShares))
      }
    }
  }

  fun setSplitCount(count: Int) {
    val clamped = count.coerceIn(2, 30)
    val meId = uiState.value.snapshot.selfPerson?.id
    draftFlow.update { current ->
      val list = current.shares.toMutableList()
      while (list.size < clamped) {
        list.add(SplitShareDraft(personId = if (list.isEmpty()) meId else null))
      }
      val resized = list.take(clamped)
      redistributeShares(current.copy(shares = resized))
    }
  }

  fun updateSplitPerson(index: Int, personId: Long) {
    draftFlow.update { current ->
      val updated = current.shares.mapIndexed { idx, s ->
        if (idx == index) s.copy(personId = personId) else s
      }
      current.copy(shares = updated)
    }
  }

  fun updateSplitAmount(index: Int, input: String) {
    draftFlow.update { current ->
      val updated = current.shares.mapIndexed { idx, s ->
        if (idx == index) s.copy(amountInput = input, manual = true) else s
      }
      redistributeShares(current.copy(shares = updated))
    }
  }

  fun splitEqually() {
    draftFlow.update { current ->
      val reset = current.shares.map { it.copy(manual = false) }
      redistributeShares(current.copy(shares = reset))
    }
  }

  private fun redistributeShares(draft: EntryDraft): EntryDraft {
    val totalPaise = CurrencyFormatter.parseToPaise(draft.amountInput) ?: 0L
    val autoIndices = draft.shares.mapIndexedNotNull { idx, s -> if (!s.manual) idx else null }
    if (autoIndices.isEmpty()) return draft
    val fixedSum = draft.shares.filter { it.manual }.sumOf { CurrencyFormatter.parseToPaise(it.amountInput) ?: 0L }
    val remaining = (totalPaise - fixedSum).coerceAtLeast(0L)
    val equalParts = LedgerEngine.equalShares(remaining, autoIndices.size)
    val autoMap = autoIndices.zip(equalParts).toMap()
    val updated = draft.shares.mapIndexed { idx, s ->
      val autoVal = autoMap[idx]
      if (autoVal != null) {
        s.copy(amountInput = CurrencyFormatter.paiseToInputString(autoVal))
      } else s
    }
    return draft.copy(shares = updated)
  }

  fun buildTransactionFromDraft(): TransactionEntity? {
    val state = uiState.value
    val d = state.draft
    val subId = d.subCategoryId ?: return null
    val sub = state.snapshot.subCategoryMap[subId] ?: return null
    val cat = state.snapshot.categoryMap[sub.categoryId] ?: return null
    val type = cat.type
    val amountPaise = CurrencyFormatter.parseToPaise(d.amountInput) ?: 0L
    val incoming = type == CategoryType.INCOME ||
      ((type == CategoryType.INVESTMENT || type == CategoryType.LOAN) && d.direction == LoanDirection.GET)
    val mainAcc = if (d.externalAccountSelected) null else d.accountId
    val splitJson = if (type == CategoryType.EXPENSE && d.splitEnabled) {
      SplitCodec.encode(
        d.shares.map {
          SplitShare(
            personId = it.personId ?: 0L,
            amountPaise = CurrencyFormatter.parseToPaise(it.amountInput) ?: -1L,
          )
        },
      )
    } else null

    return TransactionEntity(
      id = d.editingId ?: 0L,
      timestamp = d.timestampMillis,
      amountPaise = amountPaise,
      subCategoryId = subId,
      fromAccountId = if (type == CategoryType.TRANSFER || !incoming) mainAcc else null,
      toAccountId = when {
        type == CategoryType.TRANSFER -> d.toAccountId
        incoming -> mainAcc
        else -> null
      },
      personId = d.personId ?: state.snapshot.selfPerson?.id ?: 0L,
      important = d.important,
      note = d.note.trim(),
      loanDirection = if (type == CategoryType.LOAN) d.direction else null,
      loanPersonId = if (type == CategoryType.LOAN || sub.paysLoan) d.loanPersonId else null,
      splitJson = splitJson,
    )
  }

  fun checkDraftBudgetWarnings(): List<BudgetWarningBanner> {
    val state = uiState.value
    val tx = buildTransactionFromDraft() ?: return emptyList()
    if (tx.amountPaise <= 0L) return emptyList()
    val sub = state.snapshot.subCategoryMap[tx.subCategoryId] ?: return emptyList()
    val cat = state.snapshot.categoryMap[sub.categoryId] ?: return emptyList()
    val ym = LedgerEngine.yearMonthOf(tx.timestamp)

    val snapshotWithoutEditing = state.snapshot.copy(
      transactions = state.snapshot.transactions.filterNot { it.id == tx.id },
    )
    val row = BudgetEngine.monthRows(snapshotWithoutEditing, ym).firstOrNull { it.category.id == cat.id } ?: return emptyList()
    val subRow = row.subs.firstOrNull { it.sub.id == sub.id } ?: return emptyList()

    val addPaise = runCatching { BudgetEngine.counted(state.snapshot, tx) }.getOrDefault(tx.amountPaise)
    if (addPaise <= 0L) return emptyList()

    return listOf(
      Triple(sub.name, subRow.budgetPaise, subRow.actualPaise + addPaise),
      Triple("${cat.name} total", row.budgetPaise, row.actualPaise + addPaise),
    ).mapNotNull { (label, budget, actual) ->
      val lvl = BudgetEngine.level(cat.type, budget, actual)
      if (lvl == BudgetAlertLevel.NONE) null else BudgetWarningBanner(label, lvl, actual, budget)
    }
  }

  fun saveDraftTransaction(onSavedNavigateToEntries: () -> Unit) {
    val state = uiState.value
    val d = state.draft
    val catType = d.categoryId?.let { state.snapshot.categoryMap[it]?.type }
    if (d.accountId == null && !d.externalAccountSelected && catType != CategoryType.TRANSFER) {
      showToast("Choose an account.")
      return
    }
    val tx = buildTransactionFromDraft()
    if (tx == null) {
      showToast("Choose a sub category.")
      return
    }
    val error = LedgerEngine.validate(state.snapshot, tx)
    if (error != null) {
      showToast(error)
      return
    }

    val wasEditing = d.editingId != null
    viewModelScope.launch {
      repository.saveTransaction(tx)
      val rememberAcc = tx.fromAccountId ?: tx.toAccountId
      if (rememberAcc != null) preferences.setLastAccountId(rememberAcc)
      val moneyText = CurrencyFormatter.formatPaise(tx.amountPaise, state.settings.currency)
      resetDraftToFresh()
      showToast(if (wasEditing) "Entry updated" else "Saved $moneyText")
      if (wasEditing) onSavedNavigateToEntries()
    }
  }

  fun deleteEditingTransaction(onDeleted: () -> Unit) {
    val id = uiState.value.draft.editingId ?: return
    viewModelScope.launch {
      repository.deleteTransaction(id)
      resetDraftToFresh()
      showToast("Entry deleted")
      onDeleted()
    }
  }

  fun updateEntriesFilter(transform: (EntriesFilterState) -> EntriesFilterState) {
    entriesFilterFlow.update(transform)
  }

  fun shiftDashboardMonth(delta: Long) {
    dashboardMonthFlow.update { it.plusMonths(delta) }
  }

  fun setMoneySubTab(tab: MoneySubTab) {
    moneySubTabFlow.value = tab
  }

  fun jumpToAccountEntries(accountId: Long) {
    entriesFilterFlow.value = EntriesFilterState(accountId = accountId)
  }

  fun savePerson(person: PersonEntity, onCreated: ((Long) -> Unit)? = null) {
    viewModelScope.launch {
      val id = repository.savePerson(person)
      onCreated?.invoke(id)
      showToast("Saved ${person.name}")
    }
  }

  fun deletePerson(id: Long) {
    viewModelScope.launch {
      repository.deletePerson(id)
      showToast("Removed person")
    }
  }

  fun saveAccount(account: AccountEntity) {
    viewModelScope.launch {
      repository.saveAccount(account)
      showToast("Saved ${account.name}")
    }
  }

  fun deleteAccount(id: Long) {
    viewModelScope.launch {
      repository.deleteAccount(id)
      showToast("Removed account")
    }
  }

  fun saveCategory(category: CategoryEntity) {
    viewModelScope.launch {
      repository.saveCategory(category)
      showToast("Saved ${category.name}")
    }
  }

  fun deleteCategory(id: Long) {
    viewModelScope.launch {
      repository.deleteCategory(id)
      showToast("Removed category")
    }
  }

  fun saveSubCategory(sub: SubCategoryEntity) {
    viewModelScope.launch {
      repository.saveSubCategory(sub)
      showToast("Saved ${sub.name}")
    }
  }

  fun deleteSubCategory(id: Long) {
    viewModelScope.launch {
      repository.deleteSubCategory(id)
      showToast("Removed sub category")
    }
  }

  fun saveInvestmentValuation(subCategoryId: Long, valuePaise: Long) {
    viewModelScope.launch {
      repository.saveValuation(subCategoryId, valuePaise)
      showToast("Updated market value")
    }
  }

  fun setCurrency(currency: VaultCurrency) {
    viewModelScope.launch { preferences.setCurrency(currency) }
  }

  fun setDarkTheme(dark: Boolean) {
    viewModelScope.launch { preferences.setDarkTheme(dark) }
  }

  fun setTargets(savingsPct: Int, wantsPct: Int, emergencyMonths: Int) {
    viewModelScope.launch {
      preferences.setTargets(savingsPct, wantsPct, emergencyMonths)
      showToast("Targets updated")
    }
  }

  fun setAppLockEnabled(enabled: Boolean) {
    viewModelScope.launch { preferences.setAppLockEnabled(enabled) }
  }

  fun savePin(pin: String) {
    viewModelScope.launch {
      preferences.savePin(pin)
      showToast("Device PIN lock enabled")
    }
  }

  fun clearPin() {
    viewModelScope.launch {
      preferences.clearPin()
      showToast("Fallback PIN removed")
    }
  }

  fun exportEncryptedBackup(uri: Uri, passphrase: String) {
    viewModelScope.launch {
      when (val res = repository.exportEncryptedBackup(uri, passphrase)) {
        is BackupResult.Success -> {
          preferences.recordBackup(System.currentTimeMillis(), res.fileName)
          showToast("Saved encrypted backup: ${res.fileName}")
        }
        is BackupResult.Failure -> showToast(res.message)
      }
    }
  }

  fun restoreEncryptedBackup(uri: Uri, passphrase: String) {
    viewModelScope.launch {
      when (val res = repository.restoreEncryptedBackup(uri, passphrase)) {
        is RestoreResult.Success -> {
          resetDraftToFresh()
          showToast("Restored backup: ${res.fileName}")
        }
        is RestoreResult.Failure -> showToast(res.message)
      }
    }
  }

  fun exportCsv(uri: Uri) {
    viewModelScope.launch {
      when (val res = repository.exportCsv(uri, uiState.value.snapshot)) {
        is BackupResult.Success -> showToast("Exported CSV: ${res.fileName}")
        is BackupResult.Failure -> showToast(res.message)
      }
    }
  }

  fun resetAllData() {
    viewModelScope.launch {
      repository.resetAllData()
      resetDraftToFresh()
      showToast("All data reset to defaults")
    }
  }

  fun showToast(message: String) {
    toastFlow.value = message
  }

  fun clearToast() {
    toastFlow.value = null
  }
}

class TrackerViewModelFactory(private val app: ObsidianVaultApp) : ViewModelProvider.Factory {
  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    if (modelClass.isAssignableFrom(TrackerViewModel::class.java)) {
      return TrackerViewModel(app.repository, app.preferences) as T
    }
    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
  }
}
