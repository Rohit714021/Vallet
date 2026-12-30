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
import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InvestmentAssetEntity
import com.example.data.local.LoanAccountEntity
import com.example.data.local.LoanDirection
import com.example.data.local.NeedWantType
import com.example.data.local.PersonEntity
import com.example.data.local.RecurrenceFrequency
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.SplitCodec
import com.example.data.local.SplitShare
import com.example.data.local.SubCategoryEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionNature
import com.example.data.local.isInvestmentAccount
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.data.prefs.VaultPreferences
import com.example.data.prefs.VaultSettingsState
import com.example.data.local.VaultRepository
import com.example.data.security.BackupResult
import com.example.data.security.CsvImportPreviewResult
import com.example.data.security.RestoreResult
import com.example.data.security.SetupConfigReadResult
import com.example.domain.BudgetAlertLevel
import com.example.domain.BudgetEngine
import com.example.domain.CsvImportPreview
import com.example.domain.DashboardTrendRange
import com.example.domain.LedgerEngine
import com.example.domain.RecurringScheduler
import com.example.domain.VaultSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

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
  val repeatFrequency: RecurrenceFrequency? = null,
  val linkedAssetId: Long? = null,
  val linkedLoanId: Long? = null,
  val linkedInsuranceId: Long? = null,
  val transactionNature: TransactionNature? = null,
  val initialized: Boolean = false,
)

data class EntriesFilterState(
  val query: String = "",
  val fromDateMillis: Long? = null,
  val toDateMillis: Long? = null,
  val accountId: Long? = null,
  val categoryId: Long? = null,
  val subCategoryId: Long? = null,
  val importantOnly: Boolean = false,
)

fun filterEntries(
  snapshot: VaultSnapshot,
  filter: EntriesFilterState,
): List<TransactionEntity> {
  val q = filter.query.trim().lowercase()
  val fromStartMillis = filter.fromDateMillis
  val toEndMillis = filter.toDateMillis
  return snapshot.transactions.filter { tx ->
    if (fromStartMillis != null && tx.timestamp < fromStartMillis) return@filter false
    if (toEndMillis != null && tx.timestamp > toEndMillis) return@filter false
    if (filter.importantOnly && !tx.important) return@filter false
    if (filter.accountId != null && tx.fromAccountId != filter.accountId && tx.toAccountId != filter.accountId) {
      return@filter false
    }
    val sub = snapshot.subCategoryMap[tx.subCategoryId]
    if (filter.categoryId != null && sub?.categoryId != filter.categoryId) {
      return@filter false
    }
    if (filter.subCategoryId != null && tx.subCategoryId != filter.subCategoryId) {
      return@filter false
    }
    if (q.isNotEmpty()) {
      val cat = sub?.let { snapshot.categoryMap[it.categoryId] }
      val person = snapshot.personMap[tx.personId]
      val haystack = listOfNotNull(tx.note, sub?.name, cat?.name, person?.name).joinToString(" ").lowercase()
      if (!haystack.contains(q)) return@filter false
    }
    true
  }
}

enum class MoneySubTab(val label: String) {
  CONSOLE("Console"),
  INVESTMENTS("Accounts"),
  NET_WORTH("Net Worth"),
}

data class BudgetWarningBanner(
  val label: String,
  val level: BudgetAlertLevel,
  val actualPaise: Long,
  val budgetPaise: Long,
)

fun defaultMonthStartMillis(
  ym: YearMonth = YearMonth.now(),
  zone: ZoneId = ZoneId.systemDefault(),
): Long = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

fun defaultMonthEndMillis(
  ym: YearMonth = YearMonth.now(),
  zone: ZoneId = ZoneId.systemDefault(),
): Long = ym.atEndOfMonth().atTime(23, 59, 59, 999_000_000).atZone(zone).toInstant().toEpochMilli()

data class TrackerUiState(
  val snapshot: VaultSnapshot = VaultSnapshot(),
  val settings: VaultSettingsState = VaultSettingsState(),
  val draft: EntryDraft = EntryDraft(),
  val entriesFilter: EntriesFilterState = EntriesFilterState(),
  val dashboardMonth: YearMonth = YearMonth.now(),
  val dashboardFromMillis: Long = defaultMonthStartMillis(),
  val dashboardToMillis: Long = defaultMonthEndMillis(),
  val trendRange: DashboardTrendRange = DashboardTrendRange.SIX_MONTHS,
  val moneySubTab: MoneySubTab = MoneySubTab.CONSOLE,
  val csvImportPreview: CsvImportPreview? = null,
  val toastMessage: String? = null,
)

class TrackerViewModel(
  private val repository: VaultRepository,
  private val preferences: VaultPreferences,
) : ViewModel() {

  private val draftFlow = MutableStateFlow(EntryDraft())
  private val entriesFilterFlow = MutableStateFlow(EntriesFilterState())
  private val dashboardMonthFlow = MutableStateFlow(YearMonth.now())
  private val dashboardRangeFlow = MutableStateFlow(defaultMonthStartMillis() to defaultMonthEndMillis())
  private val trendRangeFlow = MutableStateFlow(DashboardTrendRange.SIX_MONTHS)
  private val moneySubTabFlow = MutableStateFlow(MoneySubTab.CONSOLE)
  private val csvImportPreviewFlow = MutableStateFlow<CsvImportPreview?>(null)
  private val toastFlow = MutableStateFlow<String?>(null)

  init {
    processDueRecurringRules(silentIfZero = true)
  }

  val uiState: StateFlow<TrackerUiState> = combine(
    repository.snapshotFlow,
    preferences.settingsFlow,
    draftFlow,
    entriesFilterFlow,
    dashboardMonthFlow,
    dashboardRangeFlow,
    trendRangeFlow,
    moneySubTabFlow,
    csvImportPreviewFlow,
    toastFlow,
  ) { values ->
    val snapshot = values[0] as VaultSnapshot
    val settings = values[1] as VaultSettingsState
    val rawDraft = values[2] as EntryDraft
    val filter = values[3] as EntriesFilterState
    val month = values[4] as YearMonth
    @Suppress("UNCHECKED_CAST")
    val dashRange = values[5] as Pair<Long, Long>
    val trendRange = values[6] as DashboardTrendRange
    val moneyTab = values[7] as MoneySubTab
    val csvPreview = values[8] as CsvImportPreview?
    val toast = values[9] as String?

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
      dashboardFromMillis = dashRange.first,
      dashboardToMillis = dashRange.second,
      trendRange = trendRange,
      moneySubTab = moneyTab,
      csvImportPreview = csvPreview,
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
    val sliceAcc = liveAccounts.firstOrNull { it.name.equals("Slice", ignoreCase = true) || it.name.contains("slice", ignoreCase = true) }
    val defaultAcc = sliceAcc
      ?: liveAccounts.firstOrNull { it.id == settings.lastAccountId }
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
      (type == CategoryType.LOAN && tx.loanDirection == LoanDirection.GET)
    val mainAccId = when (type) {
      CategoryType.TRANSFER, CategoryType.INVESTMENT -> tx.fromAccountId
      else -> if (incoming) tx.toAccountId else tx.fromAccountId
    }
    val destAccId = when (type) {
      CategoryType.TRANSFER, CategoryType.INVESTMENT -> tx.toAccountId
      else -> null
    }
    val resolvedDirection = when (type) {
      CategoryType.INVESTMENT -> if (LedgerEngine.isInvestmentWithdrawal(snapshot, tx)) LoanDirection.GET else LoanDirection.GIVE
      CategoryType.LOAN -> tx.loanDirection ?: LoanDirection.GIVE
      else -> LoanDirection.GIVE
    }
    val splitShares = SplitCodec.decode(tx.splitJson)

    draftFlow.value = EntryDraft(
      editingId = tx.id,
      timestampMillis = tx.timestamp,
      selfTransfer = type == CategoryType.TRANSFER,
      accountId = mainAccId,
      externalAccountSelected = mainAccId == null && destAccId == null && type != CategoryType.TRANSFER,
      toAccountId = destAccId,
      categoryId = sub?.categoryId,
      subCategoryId = tx.subCategoryId,
      direction = resolvedDirection,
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
      linkedAssetId = tx.linkedAssetId,
      linkedLoanId = tx.linkedLoanId,
      linkedInsuranceId = tx.linkedInsuranceId,
      transactionNature = tx.transactionNature,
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
        showToast("Add a Transaction category in Setup first.")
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
    draftFlow.update { current ->
      val defaultInvTo = if (cat?.type == CategoryType.INVESTMENT && current.toAccountId == null) {
        snapshot.accounts.firstOrNull { !it.archived && it.kind.isInvestmentAccount() && it.id != current.accountId }?.id
      } else current.toAccountId
      current.copy(
        categoryId = categoryId,
        subCategoryId = null,
        selfTransfer = cat?.type == CategoryType.TRANSFER,
        direction = LoanDirection.GIVE,
        toAccountId = if (cat?.type == CategoryType.INVESTMENT || cat?.type == CategoryType.TRANSFER) defaultInvTo else null,
        loanPersonId = null,
        linkedAssetId = if (cat?.type == CategoryType.INVESTMENT) current.linkedAssetId else null,
        linkedLoanId = if (cat?.type == CategoryType.LOAN) current.linkedLoanId else null,
        linkedInsuranceId = if (cat?.type == CategoryType.INSURANCE || cat?.type == CategoryType.EXPENSE) current.linkedInsuranceId else null,
        transactionNature = null,
        externalAccountSelected = if (cat?.type != CategoryType.EXPENSE && cat?.type != CategoryType.LOAN && cat?.type != CategoryType.INSURANCE) false else current.externalAccountSelected,
      )
    }
  }

  fun selectSubCategory(subCategoryId: Long) {
    val snapshot = uiState.value.snapshot
    val sub = snapshot.subCategoryMap[subCategoryId] ?: return
    val cat = snapshot.categoryMap[sub.categoryId] ?: return
    draftFlow.update { current ->
      val directionChangedCat = current.categoryId != cat.id
      val defaultInvTo = if (cat.type == CategoryType.INVESTMENT && current.toAccountId == null) {
        snapshot.accounts.firstOrNull { !it.archived && it.kind.isInvestmentAccount() && it.id != current.accountId }?.id
      } else current.toAccountId
      current.copy(
        categoryId = cat.id,
        subCategoryId = sub.id,
        selfTransfer = cat.type == CategoryType.TRANSFER,
        direction = if (directionChangedCat) LoanDirection.GIVE else current.direction,
        toAccountId = if (cat.type == CategoryType.INVESTMENT || cat.type == CategoryType.TRANSFER) defaultInvTo else null,
        linkedAssetId = if (cat.type == CategoryType.INVESTMENT) current.linkedAssetId else null,
        linkedLoanId = if (cat.type == CategoryType.LOAN || sub.paysLoan) current.linkedLoanId else null,
        linkedInsuranceId = if (cat.type == CategoryType.INSURANCE || cat.type == CategoryType.EXPENSE) current.linkedInsuranceId else null,
        transactionNature = if (directionChangedCat) null else current.transactionNature,
        externalAccountSelected = if (cat.type != CategoryType.EXPENSE && cat.type != CategoryType.LOAN && cat.type != CategoryType.INSURANCE) false else current.externalAccountSelected,
      )
    }
  }

  fun setDirection(direction: LoanDirection) {
    val snapshot = uiState.value.snapshot
    draftFlow.update { current ->
      if (current.direction == direction) return@update current
      val catType = current.categoryId?.let { snapshot.categoryMap[it]?.type }
      if (catType == CategoryType.INVESTMENT) {
        val nextNature = when {
          current.linkedAssetId == null -> current.transactionNature
          direction == LoanDirection.GET -> TransactionNature.SELL
          else -> TransactionNature.BUY
        }
        current.copy(
          direction = direction,
          accountId = current.toAccountId,
          toAccountId = current.accountId,
          transactionNature = nextNature,
        )
      } else {
        current.copy(direction = direction)
      }
    }
  }

  fun selectLoanPerson(personId: Long?) {
    draftFlow.update { it.copy(loanPersonId = personId) }
  }

  fun selectLinkedAsset(assetId: Long?) {
    draftFlow.update { current ->
      val nextNature = when {
        assetId == null -> null
        current.transactionNature != null -> current.transactionNature
        current.direction == LoanDirection.GET -> TransactionNature.SELL
        else -> TransactionNature.BUY
      }
      current.copy(
        linkedAssetId = assetId,
        transactionNature = nextNature,
      )
    }
  }

  fun selectLinkedLoan(loanId: Long?) {
    draftFlow.update { current ->
      current.copy(
        linkedLoanId = loanId,
        transactionNature = if (loanId != null) (current.transactionNature ?: TransactionNature.EMI_PRINCIPAL) else null,
      )
    }
  }

  fun selectLinkedInsurance(policyId: Long?) {
    draftFlow.update { current ->
      current.copy(
        linkedInsuranceId = policyId,
        transactionNature = if (policyId != null) TransactionNature.PREMIUM_PAYMENT else null,
      )
    }
  }

  fun setTransactionNature(nature: TransactionNature?) {
    draftFlow.update { current ->
      val nextDir = when (nature) {
        TransactionNature.SELL, TransactionNature.REDEMPTION, TransactionNature.DIVIDEND, TransactionNature.INTEREST -> LoanDirection.GET
        TransactionNature.BUY, TransactionNature.CONTRIBUTION -> LoanDirection.GIVE
        else -> current.direction
      }
      current.copy(transactionNature = nature, direction = nextDir)
    }
  }

  fun prefillAssetTransaction(assetId: Long, nature: TransactionNature) {
    val snapshot = uiState.value.snapshot
    val asset = snapshot.investmentAssetMap[assetId] ?: return
    val invCat = snapshot.categories.firstOrNull { it.type == CategoryType.INVESTMENT }
    val invSub = invCat?.let { cat ->
      snapshot.subCategories.firstOrNull {
        it.categoryId == cat.id && it.name.contains(asset.subType, ignoreCase = true)
      } ?: snapshot.subCategories.firstOrNull { it.categoryId == cat.id }
    }
    if (invSub == null) {
      showToast("Add an Investment category & sub category in Setup first.")
      return
    }
    val base = freshDraft(snapshot, uiState.value.settings)
    val isInflow = nature == TransactionNature.SELL ||
      nature == TransactionNature.REDEMPTION ||
      nature == TransactionNature.DIVIDEND ||
      nature == TransactionNature.INTEREST
    val bankAccId = base.accountId
    draftFlow.value = base.copy(
      categoryId = invSub.categoryId,
      subCategoryId = invSub.id,
      direction = if (isInflow) LoanDirection.GET else LoanDirection.GIVE,
      accountId = if (isInflow) null else bankAccId,
      toAccountId = if (isInflow) bankAccId else null,
      linkedAssetId = asset.id,
      transactionNature = nature,
      note = "${nature.label}: ${asset.name}",
    )
  }

  fun prefillLoanRepayment(loanId: Long) {
    val snapshot = uiState.value.snapshot
    val loan = snapshot.loanAccountMap[loanId] ?: return
    val loanCat = snapshot.categories.firstOrNull { it.type == CategoryType.LOAN }
    val loanSub = loanCat?.let { cat -> snapshot.subCategories.firstOrNull { it.categoryId == cat.id } }
    if (loanSub == null) {
      showToast("Add a Loan sub category in Setup first.")
      return
    }
    val base = freshDraft(snapshot, uiState.value.settings)
    val amt = if (loan.emiAmountPaise > 0L) loan.emiAmountPaise else loan.currentOutstandingPaise
    draftFlow.value = base.copy(
      categoryId = loanSub.categoryId,
      subCategoryId = loanSub.id,
      direction = LoanDirection.GIVE,
      linkedLoanId = loan.id,
      transactionNature = TransactionNature.EMI_PRINCIPAL,
      amountInput = if (amt > 0L) CurrencyFormatter.paiseToInputString(amt) else "",
      note = "EMI: ${loan.name}",
    )
  }

  fun prefillInsurancePremium(policyId: Long) {
    val snapshot = uiState.value.snapshot
    val policy = snapshot.insurancePolicyMap[policyId] ?: return
    val insCat = snapshot.categories.firstOrNull { it.type == CategoryType.INSURANCE }
      ?: snapshot.categories.firstOrNull { it.name.contains("insur", ignoreCase = true) }
    val insSub = insCat?.let { cat -> snapshot.subCategories.firstOrNull { it.categoryId == cat.id } }
    if (insSub == null) {
      showToast("Add an Insurance sub category in Setup first.")
      return
    }
    val base = freshDraft(snapshot, uiState.value.settings)
    draftFlow.value = base.copy(
      categoryId = insSub.categoryId,
      subCategoryId = insSub.id,
      linkedInsuranceId = policy.id,
      transactionNature = TransactionNature.PREMIUM_PAYMENT,
      amountInput = if (policy.premiumAmountPaise > 0L) CurrencyFormatter.paiseToInputString(policy.premiumAmountPaise) else "",
      note = "Premium: ${policy.policyName}",
    )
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

  fun setRepeatFrequency(frequency: RecurrenceFrequency?) {
    draftFlow.update { it.copy(repeatFrequency = frequency) }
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
        redistributeShares(current.copy(splitEnabled = true, repeatFrequency = null, shares = baseShares))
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
    val incomingSingle = type == CategoryType.INCOME ||
      (type == CategoryType.LOAN && d.direction == LoanDirection.GET)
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
      fromAccountId = when {
        type == CategoryType.TRANSFER || type == CategoryType.INVESTMENT -> mainAcc
        incomingSingle -> null
        else -> mainAcc
      },
      toAccountId = when {
        type == CategoryType.TRANSFER || type == CategoryType.INVESTMENT -> d.toAccountId
        incomingSingle -> mainAcc
        else -> null
      },
      personId = d.personId ?: state.snapshot.selfPerson?.id ?: 0L,
      important = d.important,
      note = d.note.trim(),
      loanDirection = if (type == CategoryType.LOAN || type == CategoryType.INVESTMENT) d.direction else null,
      loanPersonId = if (type == CategoryType.LOAN || sub.paysLoan) d.loanPersonId else null,
      splitJson = splitJson,
      linkedAssetId = if (type == CategoryType.INVESTMENT) d.linkedAssetId else null,
      linkedLoanId = if (type == CategoryType.LOAN || sub.paysLoan) d.linkedLoanId else null,
      linkedInsuranceId = if (type == CategoryType.INSURANCE || type == CategoryType.EXPENSE) d.linkedInsuranceId else null,
      transactionNature = d.transactionNature,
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
    if (d.accountId == null && d.toAccountId == null && !d.externalAccountSelected && catType != CategoryType.TRANSFER) {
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
    val repeatFreq = if (!wasEditing && catType != CategoryType.LOAN && !d.splitEnabled) d.repeatFrequency else null
    viewModelScope.launch {
      val savedTxId = repository.saveTransaction(tx)
      if (repeatFreq != null) {
        val subName = state.snapshot.subCategoryMap[tx.subCategoryId]?.name ?: "Recurring"
        val nextDue = RecurringScheduler.advanceTimestamp(tx.timestamp, repeatFreq)
        val ruleId = repository.saveRecurringRule(
          RecurringRuleEntity(
            title = tx.note.ifBlank { subName },
            amountPaise = tx.amountPaise,
            subCategoryId = tx.subCategoryId,
            fromAccountId = tx.fromAccountId,
            toAccountId = tx.toAccountId,
            personId = tx.personId,
            important = tx.important,
            note = tx.note,
            frequency = repeatFreq,
            nextDueTimestamp = nextDue,
            lastRunTimestamp = tx.timestamp,
            isActive = true,
          ),
        )
        repository.saveTransaction(tx.copy(id = savedTxId, recurringRuleId = ruleId))
        repository.processDueRecurringRules()
      }
      val rememberAcc = tx.fromAccountId ?: tx.toAccountId
      if (rememberAcc != null) preferences.setLastAccountId(rememberAcc)
      val moneyText = CurrencyFormatter.formatPaise(tx.amountPaise, state.settings.currency)
      resetDraftToFresh()
      val msg = when {
        wasEditing -> "Entry updated"
        repeatFreq != null -> "Saved $moneyText · Repeats ${repeatFreq.label}"
        else -> "Saved $moneyText"
      }
      showToast(msg)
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

  fun setDashboardRange(fromMillis: Long, toMillis: Long) {
    val startMs = minOf(fromMillis, toMillis)
    val endMs = maxOf(fromMillis, toMillis)
    dashboardRangeFlow.value = startMs to endMs
    val endYm = YearMonth.from(Instant.ofEpochMilli(endMs).atZone(ZoneId.systemDefault()))
    dashboardMonthFlow.value = endYm
  }

  fun selectDashboardMonthPreset(ym: YearMonth) {
    dashboardMonthFlow.value = ym
    dashboardRangeFlow.value = defaultMonthStartMillis(ym) to defaultMonthEndMillis(ym)
  }

  fun shiftDashboardMonth(delta: Long) {
    val nextYm = dashboardMonthFlow.value.plusMonths(delta)
    dashboardMonthFlow.value = nextYm
    dashboardRangeFlow.value = defaultMonthStartMillis(nextYm) to defaultMonthEndMillis(nextYm)
  }

  fun shiftDashboardYear(delta: Int) {
    val nextYm = dashboardMonthFlow.value.plusYears(delta.toLong())
    dashboardMonthFlow.value = nextYm
    dashboardRangeFlow.value = defaultMonthStartMillis(nextYm) to defaultMonthEndMillis(nextYm)
  }

  fun setTrendRange(range: DashboardTrendRange) {
    trendRangeFlow.value = range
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
      showToast("Removed entity")
    }
  }

  fun saveAccount(account: AccountEntity, onCreated: ((Long) -> Unit)? = null) {
    viewModelScope.launch {
      val id = repository.saveAccount(account)
      onCreated?.invoke(id)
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

  fun saveCategoryAllocation(
    category: CategoryEntity,
    usesPercent: Boolean,
    percent: Double,
    directPaise: Long,
  ) {
    viewModelScope.launch {
      repository.saveCategory(
        category.copy(
          allocationUsesPercent = usesPercent,
          budgetPercent = if (usesPercent) percent.coerceAtLeast(0.0) else category.budgetPercent,
          monthlyBudgetPaise = if (!usesPercent) directPaise.coerceAtLeast(0L) else category.monthlyBudgetPaise,
        ),
      )
      showToast("Saved allocation for ${category.name}")
    }
  }

  fun saveCategoryExpectedIncome(
    category: CategoryEntity,
    expectedPaise: Long,
  ) {
    viewModelScope.launch {
      repository.saveCategory(
        category.copy(
          allocationUsesPercent = false,
          budgetPercent = 0.0,
          monthlyBudgetPaise = expectedPaise.coerceAtLeast(0L),
        ),
      )
      showToast("Saved expected income for ${category.name}")
    }
  }

  fun clearBudgetAllocations() {
    viewModelScope.launch {
      repository.clearBudgetAllocations()
      showToast("Cleared manual budget allocations")
    }
  }

  fun clearExpectedIncomes() {
    viewModelScope.launch {
      repository.clearExpectedIncomes()
      showToast("Cleared expected income entries")
    }
  }

  fun reorderCategoriesByIds(orderedIds: List<Long>) {
    val byId = uiState.value.snapshot.categories.associateBy { it.id }
    val reindexed = orderedIds.mapNotNull { byId[it] }.mapIndexed { i, item -> item.copy(sortOrder = i) }
    if (reindexed.isEmpty()) return
    viewModelScope.launch {
      repository.updateCategoriesOrder(reindexed)
    }
  }

  fun reorderSubCategoriesByIds(categoryId: Long, orderedIds: List<Long>) {
    val byId = uiState.value.snapshot.subCategories
      .filter { it.categoryId == categoryId }
      .associateBy { it.id }
    val reindexed = orderedIds.mapNotNull { byId[it] }.mapIndexed { i, item -> item.copy(sortOrder = i) }
    if (reindexed.isEmpty()) return
    viewModelScope.launch {
      repository.updateSubCategoriesOrder(reindexed)
    }
  }

  fun moveCategory(categoryId: Long, delta: Int) {
    val ordered = uiState.value.snapshot.categories.sortedBy { it.sortOrder }.toMutableList()
    val idx = ordered.indexOfFirst { it.id == categoryId }
    if (idx < 0) return
    val targetIdx = idx + delta
    if (targetIdx !in ordered.indices) return
    val moved = ordered.removeAt(idx)
    ordered.add(targetIdx, moved)
    val reindexed = ordered.mapIndexed { i, item -> item.copy(sortOrder = i) }
    viewModelScope.launch {
      repository.updateCategoriesOrder(reindexed)
    }
  }

  fun moveSubCategory(categoryId: Long, subId: Long, delta: Int) {
    val ordered = uiState.value.snapshot.subCategories
      .filter { it.categoryId == categoryId }
      .sortedBy { it.sortOrder }
      .toMutableList()
    val idx = ordered.indexOfFirst { it.id == subId }
    if (idx < 0) return
    val targetIdx = idx + delta
    if (targetIdx !in ordered.indices) return
    val moved = ordered.removeAt(idx)
    ordered.add(targetIdx, moved)
    val reindexed = ordered.mapIndexed { i, item -> item.copy(sortOrder = i) }
    viewModelScope.launch {
      repository.updateSubCategoriesOrder(reindexed)
    }
  }

  fun generateBulkEntries(
    fromMillis: Long,
    toMillis: Long,
    frequency: com.example.data.local.RecurrenceFrequency,
    template: com.example.data.local.TransactionEntity,
  ) {
    viewModelScope.launch {
      val generated = com.example.domain.BulkEntryGenerator.generateTransactions(
        fromMillis = fromMillis,
        toMillis = toMillis,
        frequency = frequency,
        template = template,
      )
      if (generated.isEmpty()) {
        showToast("No entries in selected date & time range")
        return@launch
      }
      val count = repository.bulkInsertEntries(generated)
      showToast("Auto-logged $count ${if (count == 1) "entry" else "entries"} (${frequency.label})")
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

  fun saveInvestmentAsset(asset: InvestmentAssetEntity, onCreated: ((Long) -> Unit)? = null) {
    viewModelScope.launch {
      val id = repository.saveInvestmentAsset(asset)
      onCreated?.invoke(id)
      showToast("Saved asset: ${asset.name}")
    }
  }

  fun deleteInvestmentAsset(id: Long) {
    viewModelScope.launch {
      repository.deleteInvestmentAsset(id)
      showToast("Removed investment asset")
    }
  }

  fun updateAssetValuation(assetId: Long, newValuePaise: Long) {
    viewModelScope.launch {
      repository.updateAssetValuation(assetId, newValuePaise)
      showToast("Updated asset valuation")
    }
  }

  fun saveLoanAccount(loan: LoanAccountEntity, onCreated: ((Long) -> Unit)? = null) {
    viewModelScope.launch {
      val id = repository.saveLoanAccount(loan)
      onCreated?.invoke(id)
      showToast("Saved loan: ${loan.name}")
    }
  }

  fun deleteLoanAccount(id: Long) {
    viewModelScope.launch {
      repository.deleteLoanAccount(id)
      showToast("Removed loan account")
    }
  }

  fun saveInsurancePolicy(policy: InsurancePolicyEntity, onCreated: ((Long) -> Unit)? = null) {
    viewModelScope.launch {
      val id = repository.saveInsurancePolicy(policy)
      onCreated?.invoke(id)
      showToast("Saved policy: ${policy.policyName}")
    }
  }

  fun deleteInsurancePolicy(id: Long) {
    viewModelScope.launch {
      repository.deleteInsurancePolicy(id)
      showToast("Removed insurance policy")
    }
  }

  fun processDueRecurringRules(silentIfZero: Boolean = true) {
    viewModelScope.launch {
      val count = repository.processDueRecurringRules()
      if (count > 0) {
        showToast("Auto-logged $count recurring ${if (count == 1) "entry" else "entries"}")
      } else if (!silentIfZero) {
        showToast("All recurring rules are up to date")
      }
    }
  }

  fun saveRecurringRule(rule: RecurringRuleEntity) {
    viewModelScope.launch {
      repository.saveRecurringRule(rule)
      val autoLogged = if (rule.isActive) repository.processDueRecurringRules() else 0
      val msg = if (autoLogged > 0) {
        "Saved ${rule.title} · auto-logged $autoLogged ${if (autoLogged == 1) "entry" else "entries"}"
      } else {
        "Saved ${rule.title} (${rule.frequency.label})"
      }
      showToast(msg)
    }
  }

  fun toggleRecurringRuleActive(rule: RecurringRuleEntity, active: Boolean) {
    viewModelScope.launch {
      val updated = rule.copy(isActive = active)
      repository.saveRecurringRule(updated)
      val autoLogged = if (active) repository.processDueRecurringRules() else 0
      val msg = when {
        !active -> "Paused ${rule.title}"
        autoLogged > 0 -> "Resumed ${rule.title} · auto-logged $autoLogged"
        else -> "Resumed ${rule.title}"
      }
      showToast(msg)
    }
  }

  fun runRecurringRuleNow(rule: RecurringRuleEntity) {
    viewModelScope.launch {
      repository.runRecurringRuleNow(rule)
      showToast(if (rule.isReminderOnly) "Sent reminder for ${rule.title}" else "Logged ${rule.title}")
    }
  }

  fun deleteRecurringRule(id: Long) {
    viewModelScope.launch {
      repository.deleteRecurringRule(id)
      showToast("Removed recurring rule")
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
          preferences.recordBackup(System.currentTimeMillis(), res.fileName, uri.toString())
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

  fun exportSetupConfig(uri: Uri) {
    val state = uiState.value
    viewModelScope.launch {
      when (val res = repository.exportSetupConfig(uri, state.snapshot, state.settings)) {
        is BackupResult.Success -> showToast("Setup saved to ${res.fileName}")
        is BackupResult.Failure -> showToast(res.message)
      }
    }
  }

  fun importSetupConfig(uri: Uri) {
    viewModelScope.launch {
      when (val res = repository.importSetupConfig(uri)) {
        is SetupConfigReadResult.Ready -> {
          val b = res.backup
          preferences.setTargets(b.savingsTargetPct, b.wantsLimitPct, b.emergencyMonths)
          resetDraftToFresh()
          showToast("Uploaded setup: ${b.accounts.size} accounts, ${b.categories.size} categories")
        }
        is SetupConfigReadResult.Failure -> showToast(res.message)
      }
    }
  }

  fun exportCsv(uri: Uri, fromMillis: Long? = null, toMillis: Long? = null) {
    val snap = uiState.value.snapshot
    val count = snap.transactions.count { tx ->
      (fromMillis == null || tx.timestamp >= fromMillis) &&
        (toMillis == null || tx.timestamp <= toMillis)
    }
    viewModelScope.launch {
      when (val res = repository.exportCsv(uri, snap, fromMillis, toMillis)) {
        is BackupResult.Success -> showToast("Exported $count entries to ${res.fileName}")
        is BackupResult.Failure -> showToast(res.message)
      }
    }
  }

  fun exportSampleCsv(uri: Uri) {
    viewModelScope.launch {
      when (val res = repository.exportSampleCsv(uri, uiState.value.snapshot)) {
        is BackupResult.Success -> showToast("Sample CSV template exported to ${res.fileName}")
        is BackupResult.Failure -> showToast(res.message)
      }
    }
  }

  fun previewCsvImport(uri: Uri) {
    viewModelScope.launch {
      when (val res = repository.previewCsvImport(uri, uiState.value.snapshot)) {
        is CsvImportPreviewResult.Ready -> {
          val preview = res.preview
          if (preview.totalValidCount == 0 && preview.rowErrors.isNotEmpty()) {
            showToast(preview.rowErrors.first())
          } else {
            csvImportPreviewFlow.value = preview
          }
        }
        is CsvImportPreviewResult.Failure -> showToast(res.message)
      }
    }
  }

  fun confirmCsvImport(skipDuplicates: Boolean, replaceExisting: Boolean = false) {
    val preview = csvImportPreviewFlow.value ?: return
    csvImportPreviewFlow.value = null
    viewModelScope.launch {
      val imported = repository.commitCsvImport(preview, skipDuplicates, replaceExisting)
      val skippedDup = if (!replaceExisting && skipDuplicates) preview.duplicateCount else 0
      val msg = when {
        replaceExisting && imported > 0 -> "Replaced all entries with $imported imported ${if (imported == 1) "entry" else "entries"}"
        replaceExisting -> "Cleared entries (0 valid rows imported)"
        imported > 0 && skippedDup > 0 -> "Updated ledger with $imported entries (skipped $skippedDup duplicates)"
        imported > 0 -> "Updated ledger with $imported ${if (imported == 1) "entry" else "entries"}"
        skippedDup > 0 -> "No new entries imported ($skippedDup duplicates skipped)"
        else -> "No entries imported"
      }
      showToast(msg)
    }
  }

  fun dismissCsvImport() {
    csvImportPreviewFlow.value = null
  }

  fun eraseEntriesOnly() {
    viewModelScope.launch {
      repository.eraseEntriesOnly()
      resetDraftToFresh()
      showToast("All entries erased · Setup preserved")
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
