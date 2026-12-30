package com.example.domain

import com.example.data.local.AccountEntity
import com.example.data.local.AccountKind
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryType
import com.example.data.local.LoanDirection
import com.example.data.local.NeedWantType
import com.example.data.local.PersonEntity
import com.example.data.local.SubCategoryEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.isInvestmentAccount
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.data.prefs.VaultSettingsState
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class BudgetAlertLevel {
  NONE,
  NEAR,
  OVER,
}

data class SubBudgetRow(
  val sub: SubCategoryEntity,
  val budgetPaise: Long,
  val actualPaise: Long,
)

data class CategoryBudgetRow(
  val category: CategoryEntity,
  val subs: List<SubBudgetRow>,
  val budgetPaise: Long,
  val actualPaise: Long,
)

data class BudgetWarning(
  val name: String,
  val overPaise: Long,
)

data class TypeBudgetSummary(
  val actualPaise: Long,
  val budgetPaise: Long,
)

data class NeedWantSubDriver(
  val categoryName: String,
  val subRow: SubBudgetRow,
)

data class NeedWantSummary(
  val needActualPaise: Long,
  val needBudgetPaise: Long,
  val wantActualPaise: Long,
  val wantBudgetPaise: Long,
  val totalExpensePaise: Long,
  val needPctOfExpense: Double,
  val wantPctOfExpense: Double,
  val topNeeds: List<NeedWantSubDriver>,
  val topWants: List<NeedWantSubDriver>,
)

data class InvestmentHolding(
  val sub: SubCategoryEntity,
  val investedPaise: Long,
  val currentValuePaise: Long,
  val valuedAtMillis: Long?,
)

data class InvestmentAccountHolding(
  val account: AccountEntity,
  val investedPaise: Long,
  val withdrawnPaise: Long,
  val currentBalancePaise: Long,
  val pnlPaise: Long,
  val returnPct: Double?,
  val isProfit: Boolean,
  val isLoss: Boolean,
  val holdingsPct: Double = 0.0,
)

data class EntityInvestmentSummary(
  val entity: PersonEntity,
  val putInPaise: Long,
  val gotBackPaise: Long,
  val netBalancePaise: Long,
  val profitPaise: Long,
  val returnPct: Double?,
  val holdingsPct: Double,
  val accounts: List<InvestmentAccountHolding>,
)

data class EntityLoanSummary(
  val entity: PersonEntity,
  val principalLentPaise: Long,
  val principalBorrowedPaise: Long,
  val recoveredFromEntityPaise: Long,
  val repaidToEntityPaise: Long,
  val netOutstandingPaise: Long,
  val interestOrExtraPaise: Long,
  val repaymentProgressPct: Double,
  val isSettled: Boolean,
  val transactionCount: Int,
  val lastActivityMillis: Long?,
  val loanAccounts: List<AccountEntity>,
  val loanAccountBalancePaise: Long,
)

data class NetWorthSummary(
  val cashPaise: Long,
  val investmentsPaise: Long,
  val receivablePaise: Long,
  val payablePaise: Long,
  val cardAndOverdraftPaise: Long,
  val assetsPaise: Long,
  val liabilitiesPaise: Long,
  val netWorthPaise: Long,
  val holdings: List<InvestmentHolding>,
  val dues: List<DebtDelta>,
  val accountHoldings: List<InvestmentAccountHolding> = emptyList(),
  val consoleInvestmentsPaise: Long = 0L,
  val consoleLoanDebtPaise: Long = 0L,
)

enum class AdviceLevel { BAD, WARN, GOOD, INFO }

data class AdviceItem(
  val level: AdviceLevel,
  val title: String,
  val text: String,
)

enum class DashboardTrendRange(val label: String, val monthCount: Int?) {
  THREE_MONTHS("3M", 3),
  SIX_MONTHS("6M", 6),
  TWELVE_MONTHS("12M", 12),
  ALL("All", null),
}

data class BudgetSpendingTrendPoint(
  val ym: YearMonth,
  val label: String,
  val plannedBudgetPaise: Long,
  val spentPaise: Long,
  val incomePaise: Long,
)

data class TodayWidgetMetrics(
  val dailyBudgetPaise: Long,
  val spentTodayPaise: Long,
  val leftTodayPaise: Long,
  val starredCountThisMonth: Int,
  val monthlyBudgetPaise: Long = 0L,
  val spentThisMonthPaise: Long = 0L,
  val leftThisMonthPaise: Long = 0L,
)

data class BreakdownTimePoint(
  val label: String,
  val actualPaise: Long,
  val targetPaise: Long,
)

data class CategoryBudgetActualItem(
  val category: CategoryEntity,
  val budgetPaise: Long,
  val actualPaise: Long,
  val pctOfBudget: Double,
  val isOverBudget: Boolean,
)

data class BudgetVsActualSummary(
  val items: List<CategoryBudgetActualItem>,
  val underBudgetCount: Int,
  val overBudgetCount: Int,
  val underBudgetPct: Double,
  val overBudgetPct: Double,
)

object BudgetEngine {

  fun counted(snapshot: VaultSnapshot, tx: TransactionEntity): Long {
    val effect = LedgerEngine.effect(snapshot, tx)
    if (effect.type == CategoryType.INVESTMENT && LedgerEngine.isInvestmentWithdrawal(snapshot, tx)) return 0L
    if (effect.type == CategoryType.LOAN && tx.loanDirection != LoanDirection.GIVE) return 0L
    return effect.mySharePaise
  }

  fun actualsBySub(snapshot: VaultSnapshot, ym: YearMonth): Map<Long, Long> {
    val out = mutableMapOf<Long, Long>()
    for (tx in snapshot.transactions) {
      if (LedgerEngine.yearMonthOf(tx.timestamp) == ym) {
        val v = counted(snapshot, tx)
        out[tx.subCategoryId] = (out[tx.subCategoryId] ?: 0L) + v
      }
    }
    return out
  }

  fun isBudgetSubName(name: String): Boolean {
    val norm = name.trim()
    return norm.equals("Budget", ignoreCase = true) || norm.equals("Budget Move", ignoreCase = true)
  }

  fun plannedBudgetForTransactions(
    snapshot: VaultSnapshot,
    transactions: List<TransactionEntity>,
  ): Long {
    val exactIds = snapshot.subCategories
      .filter { it.name.trim().equals("Budget", ignoreCase = true) }
      .map { it.id }
      .toSet()
    val exactSum = if (exactIds.isNotEmpty()) {
      transactions.filter { it.subCategoryId in exactIds }.sumOf { counted(snapshot, it) }
    } else 0L
    if (exactSum > 0L) return exactSum

    val fallbackIds = snapshot.subCategories
      .filter { isBudgetSubName(it.name) }
      .map { it.id }
      .toSet()
    return if (fallbackIds.isNotEmpty()) {
      transactions.filter { it.subCategoryId in fallbackIds }.sumOf { counted(snapshot, it) }
    } else 0L
  }

  fun plannedMonthBudgetPaise(snapshot: VaultSnapshot, ym: YearMonth): Long {
    val monthTxns = snapshot.transactions.filter { LedgerEngine.yearMonthOf(it.timestamp) == ym }
    return plannedBudgetForTransactions(snapshot, monthTxns)
  }

  fun plannedRangeBudgetPaise(snapshot: VaultSnapshot, fromMillis: Long, toMillis: Long): Long {
    val rangeTxns = snapshot.transactions.filter { it.timestamp in fromMillis..toMillis }
    return plannedBudgetForTransactions(snapshot, rangeTxns)
  }

  fun resolveCategoryBudgetPaise(
    category: CategoryEntity,
    subRowsBudgetSum: Long,
    plannedBudgetBasisPaise: Long,
    monthCount: Int = 1,
  ): Long {
    val factor = monthCount.coerceAtLeast(1)
    return when {
      category.allocationUsesPercent && category.budgetPercent > 0.0 ->
        (plannedBudgetBasisPaise * (category.budgetPercent / 100.0)).roundToLong().coerceAtLeast(0L)
      category.monthlyBudgetPaise > 0L -> category.monthlyBudgetPaise * factor
      else -> subRowsBudgetSum * factor
    }
  }

  fun monthRows(snapshot: VaultSnapshot, ym: YearMonth): List<CategoryBudgetRow> {
    val actuals = actualsBySub(snapshot, ym)
    val plannedMonthBudget = plannedMonthBudgetPaise(snapshot, ym)
    val subsByCat = snapshot.subCategories.groupBy { it.categoryId }
    return snapshot.categories.sortedBy { it.sortOrder }.map { cat ->
      val subRows = (subsByCat[cat.id] ?: emptyList())
        .sortedBy { it.sortOrder }
        .map { sub ->
          SubBudgetRow(
            sub = sub,
            budgetPaise = sub.monthlyBudgetPaise,
            actualPaise = actuals[sub.id] ?: 0L,
          )
        }
      val subBudgetSum = subRows.sumOf { it.budgetPaise }
      val resolvedBudget = resolveCategoryBudgetPaise(cat, subBudgetSum, plannedMonthBudget, monthCount = 1)
      CategoryBudgetRow(
        category = cat,
        subs = subRows,
        budgetPaise = resolvedBudget,
        actualPaise = subRows.sumOf { it.actualPaise },
      )
    }
  }

  fun totals(rows: List<CategoryBudgetRow>): Map<CategoryType, TypeBudgetSummary> {
    return listOf(
      CategoryType.INCOME,
      CategoryType.EXPENSE,
      CategoryType.INVESTMENT,
      CategoryType.LOAN,
      CategoryType.INSURANCE,
    ).associateWith { type ->
      val matching = rows.filter { it.category.type == type }
      TypeBudgetSummary(
        actualPaise = matching.sumOf { it.actualPaise },
        budgetPaise = matching.sumOf { it.budgetPaise },
      )
    }
  }

  fun level(type: CategoryType, budgetPaise: Long, actualPaise: Long): BudgetAlertLevel {
    if ((type != CategoryType.EXPENSE && type != CategoryType.LOAN && type != CategoryType.INSURANCE) || budgetPaise <= 0L) {
      return BudgetAlertLevel.NONE
    }
    return when {
      actualPaise > budgetPaise -> BudgetAlertLevel.OVER
      actualPaise * 100L >= budgetPaise * 80L -> BudgetAlertLevel.NEAR
      else -> BudgetAlertLevel.NONE
    }
  }

  fun warnings(rows: List<CategoryBudgetRow>): List<BudgetWarning> {
    val out = mutableListOf<BudgetWarning>()
    for (row in rows) {
      val subOver = row.subs.filter {
        level(row.category.type, it.budgetPaise, it.actualPaise) == BudgetAlertLevel.OVER
      }
      subOver.forEach { s ->
        out.add(BudgetWarning("${row.category.name} › ${s.sub.name}", s.actualPaise - s.budgetPaise))
      }
      if (subOver.isEmpty() && level(row.category.type, row.budgetPaise, row.actualPaise) == BudgetAlertLevel.OVER) {
        out.add(BudgetWarning(row.category.name, row.actualPaise - row.budgetPaise))
      }
    }
    return out.sortedByDescending { it.overPaise }
  }

  fun averageShare(snapshot: VaultSnapshot): Pair<Map<Long, Long>, Long> {
    val sums = mutableMapOf<Long, Long>()
    var total = 0L
    for (tx in snapshot.transactions) {
      val type = LedgerEngine.typeOf(snapshot, tx.subCategoryId) ?: continue
      if (type != CategoryType.EXPENSE && type != CategoryType.INVESTMENT && type != CategoryType.LOAN && type != CategoryType.INSURANCE) continue
      val v = counted(snapshot, tx)
      val catId = snapshot.subCategoryMap[tx.subCategoryId]?.categoryId ?: continue
      sums[catId] = (sums[catId] ?: 0L) + v
      total += v
    }
    return sums to total
  }

  fun needWantBreakdown(rows: List<CategoryBudgetRow>): NeedWantSummary {
    val drivers = rows
      .filter { it.category.type == CategoryType.EXPENSE }
      .flatMap { r -> r.subs.map { s -> NeedWantSubDriver(r.category.name, s) } }

    val needs = drivers.filter { it.subRow.sub.needWant == NeedWantType.NEED }
    val wants = drivers.filter { it.subRow.sub.needWant == NeedWantType.WANT }

    val needActual = needs.sumOf { it.subRow.actualPaise }
    val needBudget = needs.sumOf { it.subRow.budgetPaise }
    val wantActual = wants.sumOf { it.subRow.actualPaise }
    val wantBudget = wants.sumOf { it.subRow.budgetPaise }
    val total = needActual + wantActual

    return NeedWantSummary(
      needActualPaise = needActual,
      needBudgetPaise = needBudget,
      wantActualPaise = wantActual,
      wantBudgetPaise = wantBudget,
      totalExpensePaise = total,
      needPctOfExpense = if (total > 0L) (needActual * 100.0) / total else 0.0,
      wantPctOfExpense = if (total > 0L) (wantActual * 100.0) / total else 0.0,
      topNeeds = needs.filter { it.subRow.actualPaise > 0L }
        .sortedByDescending { it.subRow.actualPaise }
        .take(3),
      topWants = wants.filter { it.subRow.actualPaise > 0L }
        .sortedByDescending { it.subRow.actualPaise }
        .take(3),
    )
  }

  fun computeEntryLiveMetrics(
    snapshot: VaultSnapshot,
    ym: YearMonth,
    selectedSubId: Long?,
    draftTx: TransactionEntity?,
    fallbackAmountPaise: Long,
    editingTxId: Long?,
    settings: VaultSettingsState = VaultSettingsState(),
  ): EntryBudgetLiveMetrics {
    val cleanSnapshot = if (editingTxId != null) {
      snapshot.copy(transactions = snapshot.transactions.filterNot { it.id == editingTxId })
    } else {
      snapshot
    }
    val rows = monthRows(cleanSnapshot, ym)
    val totalsMap = totals(rows)
    val expSummary = totalsMap[CategoryType.EXPENSE] ?: TypeBudgetSummary(0L, 0L)
    val loanSummary = totalsMap[CategoryType.LOAN] ?: TypeBudgetSummary(0L, 0L)
    val insSummary = totalsMap[CategoryType.INSURANCE] ?: TypeBudgetSummary(0L, 0L)
    val incomeSummary = totalsMap[CategoryType.INCOME] ?: TypeBudgetSummary(0L, 0L)

    val plannedSubBudget = plannedMonthBudgetPaise(cleanSnapshot, ym)
    val monthlyBudget = if (plannedSubBudget > 0L) {
      plannedSubBudget
    } else {
      expSummary.budgetPaise + loanSummary.budgetPaise + insSummary.budgetPaise
    }
    val monthlySpentBefore = expSummary.actualPaise + loanSummary.actualPaise + insSummary.actualPaise
    val daysInMonth = ym.lengthOfMonth().coerceAtLeast(1)
    val dailyBudget = monthlyBudget / daysInMonth

    val selectedSub = selectedSubId?.let { snapshot.subCategoryMap[it] }
    val selectedCat = selectedSub?.let { snapshot.categoryMap[it.categoryId] }
    val selectedType = selectedCat?.type

    val txCounted = when {
      draftTx != null && (selectedType == CategoryType.EXPENSE || selectedType == CategoryType.LOAN || selectedType == CategoryType.INSURANCE) ->
        runCatching { counted(snapshot, draftTx) }.getOrDefault(fallbackAmountPaise.coerceAtLeast(0L))
      selectedSub == null -> fallbackAmountPaise.coerceAtLeast(0L)
      else -> 0L
    }

    val subPlanned = selectedSub?.monthlyBudgetPaise ?: 0L
    val subSpentBefore = if (selectedSub != null) {
      rows.firstOrNull { it.category.id == selectedSub.categoryId }
        ?.subs?.firstOrNull { it.sub.id == selectedSub.id }
        ?.actualPaise ?: 0L
    } else 0L

    val txMonthlyPct = if (monthlyBudget > 0L && txCounted > 0L) {
      (txCounted * 100.0) / monthlyBudget
    } else 0.0
    val projectedSpent = monthlySpentBefore + txCounted
    val projectedMonthlyPct = if (monthlyBudget > 0L) {
      (projectedSpent * 100.0) / monthlyBudget
    } else 0.0
    val monthlyLeft = if (monthlyBudget > 0L) monthlyBudget - projectedSpent else 0L

    val txSubPct = if (subPlanned > 0L && txCounted > 0L) {
      (txCounted * 100.0) / subPlanned
    } else 0.0
    val projectedSubPct = if (subPlanned > 0L) {
      ((subSpentBefore + txCounted) * 100.0) / subPlanned
    } else 0.0

    val monthlyOver = projectedSpent - monthlyBudget
    val subOver = (subSpentBefore + txCounted) - subPlanned
    val monthlyAlert = level(CategoryType.EXPENSE, monthlyBudget, projectedSpent)
    val subAlert = if (selectedType != null) {
      level(selectedType, subPlanned, subSpentBefore + txCounted)
    } else BudgetAlertLevel.NONE

    // Whatever balance is in HDFC bank accounts is treated as the Emergency Fund.
    val balances = LedgerEngine.balances(cleanSnapshot)
    val hdfcFund = cleanSnapshot.accounts
      .filter { !it.archived && it.name.contains("hdfc", ignoreCase = true) }
      .sumOf { balances[it.id] ?: 0L }
      .coerceAtLeast(0L)
    val needMonths = listOf(0, 1, 2).map { offset ->
      monthRows(cleanSnapshot, ym.minusMonths(offset.toLong()))
        .filter { it.category.type == CategoryType.EXPENSE }
        .flatMap { it.subs }
        .filter { it.sub.needWant == NeedWantType.NEED }
        .sumOf { it.actualPaise }
    }.filter { it > 0L }
    val avgNeed = if (needMonths.isNotEmpty()) {
      needMonths.sum() / needMonths.size
    } else {
      val plannedNeedSubs = rows.filter { it.category.type == CategoryType.EXPENSE }
        .flatMap { it.subs }
        .filter { it.sub.needWant == NeedWantType.NEED }
        .sumOf { it.budgetPaise }
      if (plannedNeedSubs > 0L) plannedNeedSubs else monthlyBudget
    }
    val hdfcTarget = avgNeed * settings.emergencyMonths.coerceAtLeast(1)
    val hdfcPct = if (hdfcTarget > 0L) (hdfcFund * 100.0) / hdfcTarget else 0.0

    val me = cleanSnapshot.selfPerson?.id ?: 0L
    val cardDue = -cleanSnapshot.accounts
      .filter { !it.archived && it.kind == AccountKind.CREDIT_CARD && it.ownerPersonId == me }
      .sumOf { (balances[it.id] ?: 0L).coerceAtMost(0L) }
    val hudBasis = if (monthlyBudget > 0L) monthlyBudget else incomeSummary.actualPaise
    val cardDuePct = if (hudBasis > 0L) (cardDue * 100.0) / hudBasis else 0.0

    val emiSpentBefore = rows.filter { it.category.type == CategoryType.EXPENSE }
      .flatMap { r -> r.subs.map { s -> r.category to s } }
      .filter { (cat, s) -> s.sub.paysLoan || cat.name.equals("EMI", ignoreCase = true) }
      .sumOf { (_, s) -> s.actualPaise }
    val txCountsAsEmi = selectedSub != null && selectedCat != null &&
      selectedCat.type == CategoryType.EXPENSE &&
      (selectedSub.paysLoan || selectedCat.name.equals("EMI", ignoreCase = true))
    val emiTotal = emiSpentBefore + if (txCountsAsEmi) txCounted else 0L
    val emiPct = if (hudBasis > 0L) (emiTotal * 100.0) / hudBasis else 0.0

    val saveBasis = when {
      incomeSummary.actualPaise > 0L -> incomeSummary.actualPaise
      monthlyBudget > 0L -> monthlyBudget
      else -> incomeSummary.budgetPaise
    }
    val actualSavedPaise = (saveBasis - projectedSpent).coerceAtLeast(0L)
    val actualSavedPct = if (saveBasis > 0L) (actualSavedPaise * 100.0) / saveBasis else 0.0
    val targetSavePct = settings.savingsTargetPct.toDouble()

    return EntryBudgetLiveMetrics(
      monthlyBudgetPaise = monthlyBudget,
      dailyBudgetPaise = dailyBudget,
      monthlySpentBeforePaise = monthlySpentBefore,
      txCountedPaise = txCounted,
      txMonthlyPct = txMonthlyPct,
      projectedMonthlyPct = projectedMonthlyPct,
      monthlyAlert = monthlyAlert,
      monthlyOverPaise = monthlyOver.coerceAtLeast(0L),
      selectedSubName = selectedSub?.let { "${it.icon} ${it.name}" },
      selectedCategoryName = selectedCat?.name,
      subPlannedPaise = subPlanned,
      subSpentBeforePaise = subSpentBefore,
      txSubPct = txSubPct,
      projectedSubPct = projectedSubPct,
      subAlert = subAlert,
      subOverPaise = subOver.coerceAtLeast(0L),
      monthlyLeftPaise = monthlyLeft,
      alreadySpentPct = projectedMonthlyPct,
      hdfcEmergencyFundPaise = hdfcFund,
      hdfcEmergencyTargetPaise = hdfcTarget,
      hdfcEmergencyPct = hdfcPct,
      cardDuePaise = cardDue,
      cardDuePct = cardDuePct,
      emiPaise = emiTotal,
      emiPct = emiPct,
      actualSavedPct = actualSavedPct,
      targetSavePct = targetSavePct,
    )
  }

  fun spendingTrend(
    snapshot: VaultSnapshot,
    endMonth: YearMonth,
    range: DashboardTrendRange,
  ): List<BudgetSpendingTrendPoint> {
    val months: List<YearMonth> = if (range.monthCount != null) {
      (range.monthCount - 1 downTo 0).map { endMonth.minusMonths(it.toLong()) }
    } else {
      val earliest = snapshot.transactions.minOfOrNull { LedgerEngine.yearMonthOf(it.timestamp) }
      val span = if (earliest != null && !earliest.isAfter(endMonth)) {
        ChronoUnit.MONTHS.between(earliest, endMonth).toInt().coerceIn(5, 35)
      } else {
        5
      }
      (span downTo 0).map { endMonth.minusMonths(it.toLong()) }
    }
    val fmt = DateTimeFormatter.ofPattern(if (months.size > 6) "MMM yy" else "MMM", Locale.getDefault())
    return months.map { ym ->
      val totalsMap = totals(monthRows(snapshot, ym))
      val exp = totalsMap[CategoryType.EXPENSE] ?: TypeBudgetSummary(0L, 0L)
      val loan = totalsMap[CategoryType.LOAN] ?: TypeBudgetSummary(0L, 0L)
      val inc = totalsMap[CategoryType.INCOME] ?: TypeBudgetSummary(0L, 0L)
      BudgetSpendingTrendPoint(
        ym = ym,
        label = ym.format(fmt),
        plannedBudgetPaise = exp.budgetPaise + loan.budgetPaise,
        spentPaise = exp.actualPaise + loan.actualPaise,
        incomePaise = inc.actualPaise,
      )
    }
  }

  fun todayWidgetMetrics(
    snapshot: VaultSnapshot,
    nowMillis: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
  ): TodayWidgetMetrics {
    val today: LocalDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val currentYm = YearMonth.from(today)
    val totalsMap = totals(monthRows(snapshot, currentYm))
    val expBudget = totalsMap[CategoryType.EXPENSE]?.budgetPaise ?: 0L
    val loanBudget = totalsMap[CategoryType.LOAN]?.budgetPaise ?: 0L
    val expActual = totalsMap[CategoryType.EXPENSE]?.actualPaise ?: 0L
    val loanActual = totalsMap[CategoryType.LOAN]?.actualPaise ?: 0L
    val plannedSubBudget = plannedMonthBudgetPaise(snapshot, currentYm)
    val monthlyBudget = if (plannedSubBudget > 0L) plannedSubBudget else (expBudget + loanBudget)
    val dailyBudget = monthlyBudget / currentYm.lengthOfMonth().coerceAtLeast(1)

    val spentToday = snapshot.transactions
      .filter { tx -> Instant.ofEpochMilli(tx.timestamp).atZone(zone).toLocalDate() == today }
      .sumOf { tx ->
        val type = LedgerEngine.typeOf(snapshot, tx.subCategoryId)
        if (type == CategoryType.EXPENSE || type == CategoryType.LOAN) counted(snapshot, tx) else 0L
      }

    val spentThisMonth = expActual + (if (loanBudget > 0L) loanActual else 0L)
    val leftThisMonth = if (monthlyBudget > 0L) monthlyBudget - spentThisMonth else 0L

    val starredCount = snapshot.transactions.count { tx ->
      tx.important && YearMonth.from(Instant.ofEpochMilli(tx.timestamp).atZone(zone)) == currentYm
    }

    return TodayWidgetMetrics(
      dailyBudgetPaise = dailyBudget,
      spentTodayPaise = spentToday,
      leftTodayPaise = dailyBudget - spentToday,
      starredCountThisMonth = starredCount,
      monthlyBudgetPaise = monthlyBudget,
      spentThisMonthPaise = spentThisMonth,
      leftThisMonthPaise = leftThisMonth,
    )
  }

  fun breakdownTimeSeries(
    snapshot: VaultSnapshot,
    fromMillis: Long,
    toMillis: Long,
    type: CategoryType,
    rangeTargetPaise: Long,
    zone: ZoneId = ZoneId.systemDefault(),
  ): List<BreakdownTimePoint> {
    val startMs = minOf(fromMillis, toMillis)
    val endMs = maxOf(fromMillis, toMillis)
    val startDate = Instant.ofEpochMilli(startMs).atZone(zone).toLocalDate()
    val endDate = Instant.ofEpochMilli(endMs).atZone(zone).toLocalDate()
    val totalDays = (ChronoUnit.DAYS.between(startDate, endDate).toInt() + 1).coerceAtLeast(1)
    val matchingTxns = snapshot.transactions.filter { tx ->
      tx.timestamp in startMs..endMs && LedgerEngine.typeOf(snapshot, tx.subCategoryId) == type
    }

    if (totalDays <= 35) {
      val bucketCount = ((totalDays + 6) / 7).coerceIn(1, 5)
      val perBucketTarget = if (rangeTargetPaise > 0L) {
        (rangeTargetPaise.toDouble() / bucketCount.toDouble()).roundToLong()
      } else 0L
      val sums = LongArray(bucketCount)
      for (tx in matchingTxns) {
        val d = Instant.ofEpochMilli(tx.timestamp).atZone(zone).toLocalDate()
        val dayOffset = ChronoUnit.DAYS.between(startDate, d).toInt().coerceAtLeast(0)
        val b = (dayOffset / 7).coerceIn(0, bucketCount - 1)
        sums[b] += counted(snapshot, tx)
      }
      return (0 until bucketCount).map { idx ->
        BreakdownTimePoint(
          label = "W${idx + 1}",
          actualPaise = sums[idx],
          targetPaise = perBucketTarget,
        )
      }
    }

    val startYm = YearMonth.from(startDate)
    val endYm = YearMonth.from(endDate)
    val monthsCount = (ChronoUnit.MONTHS.between(startYm, endYm).toInt() + 1).coerceIn(1, 36)
    val perMonthTarget = if (rangeTargetPaise > 0L) {
      (rangeTargetPaise.toDouble() / monthsCount.toDouble()).roundToLong()
    } else 0L
    val fmt = DateTimeFormatter.ofPattern(if (monthsCount > 6) "MMM yy" else "MMM", Locale.getDefault())
    val byYm = mutableMapOf<YearMonth, Long>()
    for (tx in matchingTxns) {
      val ym = YearMonth.from(Instant.ofEpochMilli(tx.timestamp).atZone(zone))
      byYm[ym] = (byYm[ym] ?: 0L) + counted(snapshot, tx)
    }
    return (0 until monthsCount).map { offset ->
      val ym = startYm.plusMonths(offset.toLong())
      BreakdownTimePoint(
        label = ym.format(fmt),
        actualPaise = byYm[ym] ?: 0L,
        targetPaise = perMonthTarget,
      )
    }
  }

  fun rangeReport(
    snapshot: VaultSnapshot,
    fromMillis: Long,
    toMillis: Long,
    settings: VaultSettingsState,
    zone: ZoneId = ZoneId.systemDefault(),
  ): DashboardRangeReport {
    val startMs = minOf(fromMillis, toMillis)
    val endMs = maxOf(fromMillis, toMillis)
    val rangeTxns = snapshot.transactions.filter { it.timestamp in startMs..endMs }

    val startYm = YearMonth.from(Instant.ofEpochMilli(startMs).atZone(zone))
    val endYm = YearMonth.from(Instant.ofEpochMilli(endMs).atZone(zone))
    val distinctMonths = (ChronoUnit.MONTHS.between(startYm, endYm).toInt() + 1).coerceAtLeast(1)

    val plannedBudget = plannedBudgetForTransactions(snapshot, rangeTxns)
    val actualsBySub = mutableMapOf<Long, Long>()
    for (tx in rangeTxns) {
      val v = counted(snapshot, tx)
      actualsBySub[tx.subCategoryId] = (actualsBySub[tx.subCategoryId] ?: 0L) + v
    }

    val subsByCat = snapshot.subCategories.groupBy { it.categoryId }
    val catRows = snapshot.categories.sortedBy { it.sortOrder }.map { cat ->
      val subRows = (subsByCat[cat.id] ?: emptyList())
        .sortedBy { it.sortOrder }
        .map { sub ->
          SubBudgetRow(
            sub = sub,
            budgetPaise = sub.monthlyBudgetPaise * distinctMonths,
            actualPaise = actualsBySub[sub.id] ?: 0L,
          )
        }
      val subSum = (subsByCat[cat.id] ?: emptyList()).sumOf { it.monthlyBudgetPaise }
      val resolvedBudget = resolveCategoryBudgetPaise(cat, subSum, plannedBudget, distinctMonths)
      CategoryBudgetRow(
        category = cat,
        subs = subRows,
        budgetPaise = resolvedBudget,
        actualPaise = subRows.sumOf { it.actualPaise },
      )
    }

    val totalsMap = totals(catRows)
    val incomeActual = totalsMap[CategoryType.INCOME]?.actualPaise ?: 0L
    val expenseActual = totalsMap[CategoryType.EXPENSE]?.actualPaise ?: 0L
    val investActual = totalsMap[CategoryType.INVESTMENT]?.actualPaise ?: 0L
    val loanActual = totalsMap[CategoryType.LOAN]?.actualPaise ?: 0L
    val insuranceActual = totalsMap[CategoryType.INSURANCE]?.actualPaise ?: 0L

    val expectedIncomeTotal = totalsMap[CategoryType.INCOME]?.budgetPaise ?: 0L
    val allocatedOutflowTotal = (totalsMap[CategoryType.EXPENSE]?.budgetPaise ?: 0L) +
      (totalsMap[CategoryType.INVESTMENT]?.budgetPaise ?: 0L) +
      (totalsMap[CategoryType.LOAN]?.budgetPaise ?: 0L) +
      (totalsMap[CategoryType.INSURANCE]?.budgetPaise ?: 0L)

    val savingsBasis = if (plannedBudget > 0L) plannedBudget else expectedIncomeTotal
    val plannedToSave = ((savingsBasis * settings.savingsTargetPct) / 100.0).roundToLong()
    val actualSaved = incomeActual - expenseActual - insuranceActual

    val wantNeedTypes = listOf(
      CategoryType.EXPENSE,
      CategoryType.INCOME,
      CategoryType.INVESTMENT,
      CategoryType.LOAN,
    )
    val wantNeedByType = wantNeedTypes.map { type ->
      var needSum = 0L
      var wantSum = 0L
      for (row in catRows.filter { it.category.type == type }) {
        for (s in row.subs) {
          if (s.sub.needWant == NeedWantType.NEED) needSum += s.actualPaise
          else wantSum += s.actualPaise
        }
      }
      val totalType = needSum + wantSum
      WantNeedTypeRow(
        type = type,
        label = when (type) {
          CategoryType.EXPENSE -> "Expense"
          CategoryType.INCOME -> "Income"
          CategoryType.INVESTMENT -> "Invest"
          CategoryType.LOAN -> "Loan"
          CategoryType.INSURANCE -> "Insurance"
          CategoryType.TRANSFER -> "Self"
        },
        needPaise = needSum,
        wantPaise = wantSum,
        needPct = if (totalType > 0L) (needSum * 100.0) / totalType else 0.0,
        wantPct = if (totalType > 0L) (wantSum * 100.0) / totalType else 0.0,
      )
    }

    val incomeCats = catRows.filter { it.category.type == CategoryType.INCOME }
    val incomeTable = incomeCats
      .filter { it.actualPaise > 0L || it.budgetPaise > 0L }
      .sortedByDescending { maxOf(it.actualPaise, it.budgetPaise) }
      .map { row ->
        IncomeCategoryTableRow(
          category = row.category,
          receivedPaise = row.actualPaise,
          receivedPct = if (incomeActual > 0L) (row.actualPaise * 100.0) / incomeActual else 0.0,
          expectedPaise = row.budgetPaise,
          expectedPct = if (row.budgetPaise > 0L) (row.actualPaise * 100.0) / row.budgetPaise else 0.0,
        )
      }

    val expenseCats = catRows.filter { it.category.type == CategoryType.EXPENSE }
    val expenseTable = expenseCats
      .filter { it.actualPaise > 0L || it.budgetPaise > 0L }
      .sortedByDescending { maxOf(it.actualPaise, it.budgetPaise) }
      .map { row ->
        ExpenseCategoryTableRow(
          category = row.category,
          spentPaise = row.actualPaise,
          spentPct = if (expenseActual > 0L) (row.actualPaise * 100.0) / expenseActual else 0.0,
          allocatedPaise = row.budgetPaise,
          allocatedPct = if (row.budgetPaise > 0L) (row.actualPaise * 100.0) / row.budgetPaise else 0.0,
        )
      }

    return DashboardRangeReport(
      fromMillis = startMs,
      toMillis = endMs,
      distinctMonths = distinctMonths,
      plannedBudgetPaise = plannedBudget,
      incomeActualPaise = incomeActual,
      expenseActualPaise = expenseActual,
      investActualPaise = investActual,
      loanActualPaise = loanActual,
      expectedIncomeTotalPaise = expectedIncomeTotal,
      allocatedOutflowTotalPaise = allocatedOutflowTotal,
      plannedToSavePaise = plannedToSave,
      actualSavedPaise = actualSaved,
      categoryRows = catRows,
      wantNeedByType = wantNeedByType,
      incomeTable = incomeTable,
      expenseTable = expenseTable,
    )
  }

  /**
   * Dashboard shows the previous month's actual income as the current month's Income KPI
   * and Income Breakdown reference.
   */
  fun previousMonthReport(
    snapshot: VaultSnapshot,
    activeMonth: YearMonth,
    settings: VaultSettingsState,
    zone: ZoneId = ZoneId.systemDefault(),
  ): DashboardRangeReport {
    val prevMonth = activeMonth.minusMonths(1)
    val startMs = prevMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val endMs = prevMonth.atEndOfMonth().atTime(23, 59, 59, 999_000_000).atZone(zone).toInstant().toEpochMilli()
    return rangeReport(snapshot, startMs, endMs, settings, zone)
  }

  fun monthlyCategoryMatrix(
    snapshot: VaultSnapshot,
    year: Int,
    zone: ZoneId = ZoneId.systemDefault(),
  ): MonthlyCategoryMatrix {
    val sums = mutableMapOf<Pair<Long, Int>, Long>()
    for (tx in snapshot.transactions) {
      val zdt = Instant.ofEpochMilli(tx.timestamp).atZone(zone)
      if (zdt.year != year) continue
      val catId = snapshot.subCategoryMap[tx.subCategoryId]?.categoryId ?: continue
      val value = counted(snapshot, tx)
      val key = catId to zdt.monthValue
      sums[key] = (sums[key] ?: 0L) + value
    }

    val rows = snapshot.categories
      .sortedBy { it.sortOrder }
      .map { cat ->
        val months = (1..12).map { m -> sums[cat.id to m] ?: 0L }
        MonthlyCategoryMatrixRow(
          category = cat,
          monthlyPaise = months,
          totalPaise = months.sum(),
        )
      }

    val savedByMonth = (1..12).map { idx ->
      val mIdx = idx - 1
      val inc = rows.filter { it.category.type == CategoryType.INCOME }.sumOf { it.monthlyPaise[mIdx] }
      val exp = rows.filter { it.category.type == CategoryType.EXPENSE }.sumOf { it.monthlyPaise[mIdx] }
      inc - exp
    }

    return MonthlyCategoryMatrix(
      year = year,
      rows = rows,
      savedByMonthPaise = savedByMonth,
    )
  }

  fun yearlyCategoryMatrix(
    snapshot: VaultSnapshot,
    zone: ZoneId = ZoneId.systemDefault(),
  ): YearlyCategoryMatrix {
    val yearsSet = snapshot.transactions
      .map { Instant.ofEpochMilli(it.timestamp).atZone(zone).year }
      .toSortedSet()
    if (yearsSet.isEmpty()) {
      yearsSet.add(LocalDate.now(zone).year)
    }
    val years = yearsSet.toList()
    val sums = mutableMapOf<Pair<Long, Int>, Long>()
    for (tx in snapshot.transactions) {
      val year = Instant.ofEpochMilli(tx.timestamp).atZone(zone).year
      val catId = snapshot.subCategoryMap[tx.subCategoryId]?.categoryId ?: continue
      val value = counted(snapshot, tx)
      val key = catId to year
      sums[key] = (sums[key] ?: 0L) + value
    }

    val rows = snapshot.categories
      .sortedBy { it.sortOrder }
      .map { cat ->
        val byYear = years.associateWith { yr -> sums[cat.id to yr] ?: 0L }
        YearlyCategoryMatrixRow(
          category = cat,
          paiseByYear = byYear,
          totalPaise = byYear.values.sum(),
        )
      }

    val savedByYear = years.associateWith { yr ->
      val inc = rows.filter { it.category.type == CategoryType.INCOME }.sumOf { it.paiseByYear[yr] ?: 0L }
      val exp = rows.filter { it.category.type == CategoryType.EXPENSE }.sumOf { it.paiseByYear[yr] ?: 0L }
      inc - exp
    }

    return YearlyCategoryMatrix(
      years = years,
      rows = rows,
      savedByYearPaise = savedByYear,
    )
  }

  fun budgetVsActualSummary(rows: List<CategoryBudgetRow>): BudgetVsActualSummary {
    val outflowRows = rows.filter {
      it.category.type == CategoryType.EXPENSE ||
        it.category.type == CategoryType.INVESTMENT ||
        it.category.type == CategoryType.LOAN ||
        it.category.type == CategoryType.INSURANCE
    }
    val items = outflowRows.map { row ->
      val budget = row.budgetPaise.coerceAtLeast(0L)
      val actual = row.actualPaise.coerceAtLeast(0L)
      val pct = when {
        budget > 0L -> (actual * 100.0) / budget.toDouble()
        actual > 0L -> 100.0
        else -> 0.0
      }
      val over = actual > budget
      CategoryBudgetActualItem(
        category = row.category,
        budgetPaise = budget,
        actualPaise = actual,
        pctOfBudget = pct,
        isOverBudget = over,
      )
    }
    val activeItems = items.filter { it.budgetPaise > 0L || it.actualPaise > 0L }
    val overCount = activeItems.count { it.isOverBudget }
    val underCount = activeItems.count { !it.isOverBudget && it.budgetPaise > 0L }
    val totalBudget = items.sumOf { it.budgetPaise }
    val underHeadroom = activeItems
      .filter { !it.isOverBudget && it.budgetPaise > it.actualPaise }
      .sumOf { it.budgetPaise - it.actualPaise }
    val overExcess = activeItems
      .filter { it.isOverBudget }
      .sumOf { it.actualPaise - it.budgetPaise }
    return BudgetVsActualSummary(
      items = items,
      underBudgetCount = underCount,
      overBudgetCount = overCount,
      underBudgetPct = if (totalBudget > 0L) (underHeadroom * 100.0) / totalBudget else 0.0,
      overBudgetPct = if (totalBudget > 0L) (overExcess * 100.0) / totalBudget else 0.0,
    )
  }
}

data class WantNeedTypeRow(
  val type: CategoryType,
  val label: String,
  val needPaise: Long,
  val wantPaise: Long,
  val needPct: Double,
  val wantPct: Double,
)

data class IncomeCategoryTableRow(
  val category: CategoryEntity,
  val receivedPaise: Long,
  val receivedPct: Double,
  val expectedPaise: Long,
  val expectedPct: Double,
)

data class ExpenseCategoryTableRow(
  val category: CategoryEntity,
  val spentPaise: Long,
  val spentPct: Double,
  val allocatedPaise: Long,
  val allocatedPct: Double,
)

data class DashboardRangeReport(
  val fromMillis: Long,
  val toMillis: Long,
  val distinctMonths: Int,
  val plannedBudgetPaise: Long,
  val incomeActualPaise: Long,
  val expenseActualPaise: Long,
  val investActualPaise: Long,
  val loanActualPaise: Long,
  val expectedIncomeTotalPaise: Long,
  val allocatedOutflowTotalPaise: Long,
  val plannedToSavePaise: Long,
  val actualSavedPaise: Long,
  val categoryRows: List<CategoryBudgetRow>,
  val wantNeedByType: List<WantNeedTypeRow>,
  val incomeTable: List<IncomeCategoryTableRow>,
  val expenseTable: List<ExpenseCategoryTableRow>,
)

data class MonthlyCategoryMatrixRow(
  val category: CategoryEntity,
  val monthlyPaise: List<Long>,
  val totalPaise: Long,
)

data class MonthlyCategoryMatrix(
  val year: Int,
  val rows: List<MonthlyCategoryMatrixRow>,
  val savedByMonthPaise: List<Long>,
)

data class YearlyCategoryMatrixRow(
  val category: CategoryEntity,
  val paiseByYear: Map<Int, Long>,
  val totalPaise: Long,
)

data class YearlyCategoryMatrix(
  val years: List<Int>,
  val rows: List<YearlyCategoryMatrixRow>,
  val savedByYearPaise: Map<Int, Long>,
)

data class EntryBudgetLiveMetrics(
  val monthlyBudgetPaise: Long,
  val dailyBudgetPaise: Long,
  val monthlySpentBeforePaise: Long,
  val txCountedPaise: Long,
  val txMonthlyPct: Double,
  val projectedMonthlyPct: Double,
  val monthlyAlert: BudgetAlertLevel,
  val monthlyOverPaise: Long,
  val selectedSubName: String?,
  val selectedCategoryName: String?,
  val subPlannedPaise: Long,
  val subSpentBeforePaise: Long,
  val txSubPct: Double,
  val projectedSubPct: Double,
  val subAlert: BudgetAlertLevel,
  val subOverPaise: Long,
  val monthlyLeftPaise: Long = 0L,
  val alreadySpentPct: Double = 0.0,
  val hdfcEmergencyFundPaise: Long = 0L,
  val hdfcEmergencyTargetPaise: Long = 0L,
  val hdfcEmergencyPct: Double = 0.0,
  val cardDuePaise: Long = 0L,
  val cardDuePct: Double = 0.0,
  val emiPaise: Long = 0L,
  val emiPct: Double = 0.0,
  val actualSavedPct: Double = 0.0,
  val targetSavePct: Double = 20.0,
)

object PortfolioEngine {

  fun holdings(snapshot: VaultSnapshot, asOfMillis: Long? = null): List<InvestmentHolding> {
    val txns = LedgerEngine.upTo(snapshot, asOfMillis)
    val invSubs = snapshot.subCategories.filter {
      snapshot.categoryMap[it.categoryId]?.type == CategoryType.INVESTMENT
    }
    return invSubs.mapNotNull { sub ->
      // Transactions routed to/from a dedicated investment/demat/crypto account or linked to a
      // Console Investment Asset are tracked separately so netWorth() never double-counts them.
      val flows = txns.filter { tx ->
        if (tx.subCategoryId != sub.id) return@filter false
        if (tx.linkedAssetId != null) return@filter false
        val fromInv = tx.fromAccountId?.let { snapshot.accountMap[it]?.kind?.isInvestmentAccount() } == true
        val toInv = tx.toAccountId?.let { snapshot.accountMap[it]?.kind?.isInvestmentAccount() } == true
        !fromInv && !toInv
      }.map { tx ->
        val sign = if (LedgerEngine.isInvestmentWithdrawal(snapshot, tx)) -1L else 1L
        tx.timestamp to (sign * tx.amountPaise)
      }
      val invested = sub.openingInvestedPaise + flows.sumOf { it.second }
      val latestVal = snapshot.valuations
        .filter { it.subCategoryId == sub.id && (asOfMillis == null || it.timestamp <= asOfMillis) }
        .maxByOrNull { it.timestamp }
      val currentVal = if (latestVal != null) {
        latestVal.valuePaise + flows.filter { it.first > latestVal.timestamp }.sumOf { it.second }
      } else {
        invested
      }
      val clampedValue = currentVal.coerceAtLeast(0L)
      if (invested == 0L && clampedValue == 0L) null
      else InvestmentHolding(sub, invested, clampedValue, latestVal?.timestamp)
    }
  }

  fun computeInvestmentReturn(
    investedPaise: Long,
    withdrawnPaise: Long,
  ): Triple<Long, Double?, Pair<Boolean, Boolean>> {
    if (withdrawnPaise <= 0L || investedPaise <= 0L) {
      return Triple(0L, null, false to false)
    }
    val pnl = withdrawnPaise - investedPaise
    val pct = (pnl * 100.0) / investedPaise.toDouble()
    return Triple(pnl, pct, (pnl > 0L) to (pnl < 0L))
  }

  fun investmentAccountHoldings(
    snapshot: VaultSnapshot,
    asOfMillis: Long? = null,
  ): List<InvestmentAccountHolding> {
    val me = snapshot.selfPerson?.id ?: 0L
    val txns = LedgerEngine.upTo(snapshot, asOfMillis)
    val balances = LedgerEngine.balances(snapshot, asOfMillis)

    // Accounts explicitly marked Investment/Demat/Crypto, plus any account owned by self that
    // directly participates in an Investment transaction.
    val invAccountIds = linkedSetOf<Long>()
    snapshot.accounts.filter { it.ownerPersonId == me && it.kind.isInvestmentAccount() }.forEach {
      invAccountIds.add(it.id)
    }
    txns.forEach { tx ->
      if (LedgerEngine.typeOf(snapshot, tx.subCategoryId) == CategoryType.INVESTMENT) {
        val withdrawal = LedgerEngine.isInvestmentWithdrawal(snapshot, tx)
        if (!withdrawal && tx.toAccountId != null) {
          snapshot.accountMap[tx.toAccountId]?.takeIf { it.ownerPersonId == me }?.let { invAccountIds.add(it.id) }
        }
        if (withdrawal && tx.fromAccountId != null) {
          snapshot.accountMap[tx.fromAccountId]?.takeIf { it.ownerPersonId == me }?.let { invAccountIds.add(it.id) }
        }
      }
    }

    val rawHoldings = invAccountIds.mapNotNull { accId ->
      val acc = snapshot.accountMap[accId] ?: return@mapNotNull null
      var invested = acc.openingBalancePaise.coerceAtLeast(0L)
      var withdrawn = 0L

      txns.forEach { tx ->
        val type = LedgerEngine.typeOf(snapshot, tx.subCategoryId)
        val fromKind = tx.fromAccountId?.let { snapshot.accountMap[it]?.kind }
        val toKind = tx.toAccountId?.let { snapshot.accountMap[it]?.kind }
        when (type) {
          CategoryType.INVESTMENT -> {
            val isWithdrawal = LedgerEngine.isInvestmentWithdrawal(snapshot, tx)
            if (!isWithdrawal && tx.toAccountId == acc.id) {
              invested += tx.amountPaise
            } else if (isWithdrawal && tx.fromAccountId == acc.id) {
              withdrawn += tx.amountPaise
            }
          }
          CategoryType.TRANSFER -> {
            if (acc.kind.isInvestmentAccount()) {
              if (tx.toAccountId == acc.id && fromKind?.isInvestmentAccount() != true) {
                invested += tx.amountPaise
              } else if (tx.fromAccountId == acc.id && toKind?.isInvestmentAccount() != true) {
                withdrawn += tx.amountPaise
              }
            }
          }
          else -> Unit
        }
      }

      if (acc.archived && invested == 0L && withdrawn == 0L) return@mapNotNull null
      if (!acc.kind.isInvestmentAccount() && invested == 0L && withdrawn == 0L) return@mapNotNull null

      val rawBalance = balances[acc.id] ?: 0L
      val remainingBalance = rawBalance.coerceAtLeast(0L)
      val (pnl, pct, flags) = computeInvestmentReturn(invested, withdrawn)
      InvestmentAccountHolding(
        account = acc,
        investedPaise = invested,
        withdrawnPaise = withdrawn,
        currentBalancePaise = remainingBalance,
        pnlPaise = pnl,
        returnPct = pct,
        isProfit = flags.first,
        isLoss = flags.second,
      )
    }

    val totalHoldingWeight = rawHoldings.sumOf { h ->
      if (h.currentBalancePaise > 0L) h.currentBalancePaise else (h.investedPaise - h.withdrawnPaise).coerceAtLeast(0L)
    }
    return rawHoldings.map { h ->
      val weight = if (h.currentBalancePaise > 0L) h.currentBalancePaise else (h.investedPaise - h.withdrawnPaise).coerceAtLeast(0L)
      val pct = if (totalHoldingWeight > 0L) (weight * 100.0) / totalHoldingWeight.toDouble() else 0.0
      h.copy(holdingsPct = pct)
    }
  }

  fun isLoanEntity(snapshot: VaultSnapshot, entity: PersonEntity, asOfMillis: Long? = null): Boolean {
    if (entity.isSelf) return false
    if (entity.isLoanEntity) return true
    if (snapshot.accounts.any { it.ownerPersonId == entity.id && it.kind == AccountKind.LOAN }) return true
    val txns = LedgerEngine.upTo(snapshot, asOfMillis)
    return txns.any { tx ->
      val type = LedgerEngine.typeOf(snapshot, tx.subCategoryId)
      tx.loanPersonId == entity.id || (type == CategoryType.LOAN && tx.personId == entity.id)
    }
  }

  fun entityInvestmentSummaries(
    snapshot: VaultSnapshot,
    asOfMillis: Long? = null,
  ): List<EntityInvestmentSummary> {
    val txns = LedgerEngine.upTo(snapshot, asOfMillis)
    val balances = LedgerEngine.balances(snapshot, asOfMillis)
    val nonLoanEntities = snapshot.persons.filter { !it.isSelf && !isLoanEntity(snapshot, it, asOfMillis) }

    val draftSummaries = nonLoanEntities.map { entity ->
      val ownedAccounts = snapshot.accounts.filter { it.ownerPersonId == entity.id && !it.archived }
      val ownedIds = ownedAccounts.map { it.id }.toSet()

      val accRows = ownedAccounts.map { acc ->
        var putIn = acc.openingBalancePaise.coerceAtLeast(0L)
        var gotBack = 0L
        txns.forEach { tx ->
          val type = LedgerEngine.typeOf(snapshot, tx.subCategoryId)
          if (tx.toAccountId == acc.id) {
            putIn += tx.amountPaise
          }
          if (tx.fromAccountId == acc.id) {
            gotBack += tx.amountPaise
          }
          if (tx.fromAccountId == null && tx.toAccountId == null && tx.personId == entity.id && type == CategoryType.INCOME) {
            gotBack += tx.amountPaise
          }
        }
        val bal = (balances[acc.id] ?: 0L).coerceAtLeast(0L)
        val (pnl, pct, flags) = computeInvestmentReturn(putIn, gotBack)
        InvestmentAccountHolding(
          account = acc,
          investedPaise = putIn,
          withdrawnPaise = gotBack,
          currentBalancePaise = bal,
          pnlPaise = pnl,
          returnPct = pct,
          isProfit = flags.first,
          isLoss = flags.second,
        )
      }

      var putInTotal = accRows.sumOf { it.investedPaise }
      var gotBackTotal = accRows.sumOf { it.withdrawnPaise }
      txns.forEach { tx ->
        val touchesOwned = (tx.fromAccountId != null && tx.fromAccountId in ownedIds) ||
          (tx.toAccountId != null && tx.toAccountId in ownedIds)
        if (!touchesOwned && tx.personId == entity.id) {
          when (LedgerEngine.typeOf(snapshot, tx.subCategoryId)) {
            CategoryType.INCOME -> gotBackTotal += tx.amountPaise
            CategoryType.INVESTMENT -> {
              if (LedgerEngine.isInvestmentWithdrawal(snapshot, tx)) gotBackTotal += tx.amountPaise
              else putInTotal += tx.amountPaise
            }
            CategoryType.EXPENSE -> putInTotal += tx.amountPaise
            else -> Unit
          }
        }
      }

      val netBal = accRows.sumOf { it.currentBalancePaise }
      val profit = (gotBackTotal - putInTotal).coerceAtLeast(0L)
      val returnPct = if (putInTotal > 0L && gotBackTotal > 0L) {
        ((gotBackTotal - putInTotal) * 100.0) / putInTotal.toDouble()
      } else null

      EntityInvestmentSummary(
        entity = entity,
        putInPaise = putInTotal,
        gotBackPaise = gotBackTotal,
        netBalancePaise = netBal,
        profitPaise = profit,
        returnPct = returnPct,
        holdingsPct = 0.0,
        accounts = accRows,
      )
    }

    val totalPortfolioBasis = draftSummaries.sumOf { s ->
      if (s.netBalancePaise > 0L) s.netBalancePaise else (s.putInPaise - s.gotBackPaise).coerceAtLeast(0L)
    }.let { entityBasis ->
      val selfAccBasis = investmentAccountHoldings(snapshot, asOfMillis).sumOf { h ->
        if (h.currentBalancePaise > 0L) h.currentBalancePaise else (h.investedPaise - h.withdrawnPaise).coerceAtLeast(0L)
      }
      entityBasis + selfAccBasis
    }

    return draftSummaries.map { s ->
      val entityWeight = if (s.netBalancePaise > 0L) s.netBalancePaise else (s.putInPaise - s.gotBackPaise).coerceAtLeast(0L)
      val entityPct = if (totalPortfolioBasis > 0L) (entityWeight * 100.0) / totalPortfolioBasis.toDouble() else 0.0
      val updatedAccounts = s.accounts.map { a ->
        val w = if (a.currentBalancePaise > 0L) a.currentBalancePaise else (a.investedPaise - a.withdrawnPaise).coerceAtLeast(0L)
        val pct = if (totalPortfolioBasis > 0L) (w * 100.0) / totalPortfolioBasis.toDouble() else 0.0
        a.copy(holdingsPct = pct)
      }
      s.copy(holdingsPct = entityPct, accounts = updatedAccounts)
    }
  }

  fun entityLoanSummaries(
    snapshot: VaultSnapshot,
    asOfMillis: Long? = null,
  ): List<EntityLoanSummary> {
    val me = snapshot.selfPerson?.id ?: 0L
    val txns = LedgerEngine.upTo(snapshot, asOfMillis)
    val balances = LedgerEngine.balances(snapshot, asOfMillis)
    val dues = LedgerEngine.dues(snapshot, asOfMillis)
    val loanEntities = snapshot.persons.filter { !it.isSelf && isLoanEntity(snapshot, it, asOfMillis) }

    return loanEntities.map { entity ->
      var lent = entity.openingDuePaise.coerceAtLeast(0L)
      var borrowed = (-entity.openingDuePaise).coerceAtLeast(0L)
      var recovered = 0L
      var repaid = 0L
      var count = 0
      var lastTs: Long? = null

      val dueEntry = dues.firstOrNull {
        (it.debtorId == entity.id && it.creditorId == me) ||
          (it.creditorId == entity.id && it.debtorId == me)
      }
      val netOutstanding = when {
        dueEntry == null -> 0L
        dueEntry.debtorId == entity.id -> dueEntry.amountPaise
        else -> -dueEntry.amountPaise
      }

      txns.forEach { tx ->
        val effect = LedgerEngine.effect(snapshot, tx)
        val touchesLoanEntity = tx.loanPersonId == entity.id ||
          effect.debts.any { it.debtorId == entity.id || it.creditorId == entity.id }
        if (!touchesLoanEntity) return@forEach
        count++
        lastTs = if (lastTs == null) tx.timestamp else maxOf(lastTs!!, tx.timestamp)

        effect.debts.forEach { d ->
          if (d.debtorId == entity.id && d.creditorId == me) {
            if (netOutstanding < 0L) repaid += d.amountPaise else lent += d.amountPaise
          } else if (d.creditorId == entity.id && d.debtorId == me) {
            if (netOutstanding > 0L) recovered += d.amountPaise else borrowed += d.amountPaise
          }
        }
      }

      // Compute balanced loan view directly from I gave vs I got totals when net direction flips/settles
      var totalGaveToEntity = entity.openingDuePaise.coerceAtLeast(0L)
      var totalGotFromEntity = (-entity.openingDuePaise).coerceAtLeast(0L)
      txns.forEach { tx ->
        val effect = LedgerEngine.effect(snapshot, tx)
        effect.debts.forEach { d ->
          if (d.debtorId == entity.id && d.creditorId == me) totalGaveToEntity += d.amountPaise
          else if (d.creditorId == entity.id && d.debtorId == me) totalGotFromEntity += d.amountPaise
        }
      }

      val principalLent = totalGaveToEntity
      val principalBorrowed = totalGotFromEntity
      val isLenderMode = netOutstanding >= 0L && principalLent >= principalBorrowed
      val basis = if (isLenderMode) principalLent else principalBorrowed
      val settledAmt = if (isLenderMode) totalGotFromEntity else totalGaveToEntity
      val progress = when {
        basis > 0L -> ((settledAmt * 100.0) / basis.toDouble()).coerceIn(0.0, 100.0)
        count > 0 && netOutstanding == 0L -> 100.0
        else -> 0.0
      }
      val extraInterest = if (basis > 0L && settledAmt > basis) settledAmt - basis else 0L

      val loanAccounts = snapshot.accounts.filter {
        !it.archived && it.ownerPersonId == entity.id && it.kind == AccountKind.LOAN
      }
      val loanAccBalance = loanAccounts.sumOf { balances[it.id] ?: 0L }

      EntityLoanSummary(
        entity = entity,
        principalLentPaise = principalLent,
        principalBorrowedPaise = principalBorrowed,
        recoveredFromEntityPaise = totalGotFromEntity,
        repaidToEntityPaise = totalGaveToEntity,
        netOutstandingPaise = netOutstanding,
        interestOrExtraPaise = extraInterest,
        repaymentProgressPct = progress,
        isSettled = netOutstanding == 0L && (count > 0 || loanAccounts.isNotEmpty()),
        transactionCount = count,
        lastActivityMillis = lastTs,
        loanAccounts = loanAccounts,
        loanAccountBalancePaise = loanAccBalance,
      )
    }
  }

  fun netWorth(snapshot: VaultSnapshot, asOfMillis: Long? = null): NetWorthSummary {
    val me = snapshot.selfPerson?.id ?: 0L
    val balances = LedgerEngine.balances(snapshot, asOfMillis)
    val myAccounts = snapshot.accounts.filter { it.ownerPersonId == me }
    val cashAccounts = myAccounts.filter { !it.kind.isInvestmentAccount() }
    val invAccounts = myAccounts.filter { it.kind.isInvestmentAccount() }

    val cash = cashAccounts.sumOf { acc -> (balances[acc.id] ?: 0L).coerceAtLeast(0L) }
    val cardAndOverdraft = -cashAccounts.sumOf { acc -> (balances[acc.id] ?: 0L).coerceAtMost(0L) }

    val holdings = holdings(snapshot, asOfMillis)
    val accountHoldings = investmentAccountHoldings(snapshot, asOfMillis)
    val invAccountBalanceSum = invAccounts.sumOf { acc -> (balances[acc.id] ?: 0L).coerceAtLeast(0L) }

    val txnsUpTo = LedgerEngine.upTo(snapshot, asOfMillis)
    val consoleInv = if (asOfMillis == null) {
      snapshot.investmentAssets.filter { it.isActive }.sumOf { it.currentValuePaise.coerceAtLeast(0L) }
    } else {
      snapshot.investmentAssets.filter { it.isActive && it.setupDate <= asOfMillis }.sumOf { asset ->
        var value = asset.initialPrincipalPaise.coerceAtLeast(0L)
        txnsUpTo.filter { it.linkedAssetId == asset.id }.forEach { tx ->
          value = ConsoleEngine.applyAssetDelta(
            asset.copy(currentValuePaise = value),
            tx.transactionNature,
            tx.amountPaise,
          ).currentValuePaise
        }
        value.coerceAtLeast(0L)
      }
    }

    val consoleLoanDebt = if (asOfMillis == null) {
      snapshot.loanAccounts.filter { !it.isClosed }.sumOf { it.currentOutstandingPaise.coerceAtLeast(0L) }
    } else {
      snapshot.loanAccounts.filter { it.startDate <= asOfMillis }.sumOf { loan ->
        var cur = loan.totalSanctionedPaise.coerceAtLeast(0L)
        txnsUpTo.filter { it.linkedLoanId == loan.id }.forEach { tx ->
          cur = ConsoleEngine.applyLoanDelta(
            loan.copy(currentOutstandingPaise = cur, isClosed = false),
            tx.transactionNature,
            tx.amountPaise,
          ).currentOutstandingPaise
        }
        cur.coerceAtLeast(0L)
      }
    }

    val investments = holdings.sumOf { it.currentValuePaise } + invAccountBalanceSum + consoleInv

    val dues = LedgerEngine.dues(snapshot, asOfMillis)
    val receivable = dues.filter { it.creditorId == me }.sumOf { it.amountPaise }
    val payable = dues.filter { it.debtorId == me }.sumOf { it.amountPaise }
    val assets = cash + investments + receivable
    val liabilities = cardAndOverdraft + payable + consoleLoanDebt

    return NetWorthSummary(
      cashPaise = cash,
      investmentsPaise = investments,
      receivablePaise = receivable,
      payablePaise = payable,
      cardAndOverdraftPaise = cardAndOverdraft,
      assetsPaise = assets,
      liabilitiesPaise = liabilities,
      netWorthPaise = assets - liabilities,
      holdings = holdings,
      dues = dues,
      accountHoldings = accountHoldings,
      consoleInvestmentsPaise = consoleInv,
      consoleLoanDebtPaise = consoleLoanDebt,
    )
  }
}

object AdviceEngine {

  private fun pctText(part: Long, whole: Long): String =
    CurrencyFormatter.formatPercent(part, whole, zeroFallback = "—")

  fun generate(
    snapshot: VaultSnapshot,
    ym: YearMonth,
    settings: VaultSettingsState,
    currency: VaultCurrency = settings.currency,
  ): List<AdviceItem> {
    val rows = BudgetEngine.monthRows(snapshot, ym)
    val totals = BudgetEngine.totals(rows)
    val nw = PortfolioEngine.netWorth(snapshot)
    val me = snapshot.selfPerson?.id ?: 0L
    val out = mutableListOf<AdviceItem>()

    fun money(p: Long) = CurrencyFormatter.formatPaise(p, currency)
    fun add(level: AdviceLevel, title: String, text: String) {
      out.add(AdviceItem(level, title, text))
    }

    val incomeSum = totals[CategoryType.INCOME] ?: TypeBudgetSummary(0L, 0L)
    val expenseSum = totals[CategoryType.EXPENSE] ?: TypeBudgetSummary(0L, 0L)
    val investSum = totals[CategoryType.INVESTMENT] ?: TypeBudgetSummary(0L, 0L)
    val loanSum = totals[CategoryType.LOAN] ?: TypeBudgetSummary(0L, 0L)

    val income = if (incomeSum.actualPaise > 0L) incomeSum.actualPaise else incomeSum.budgetPaise
    val expRows = rows.filter { it.category.type == CategoryType.EXPENSE }
      .flatMap { r -> r.subs.map { s -> r.category.name to s } }

    if (income <= 0L) {
      add(AdviceLevel.INFO, "Add your income", "Record income or set income budgets to unlock savings and investing advice.")
    }

    val warns = BudgetEngine.warnings(rows)
    if (warns.isNotEmpty()) {
      val topText = warns.take(3).joinToString(", ") { "${it.name} by ${money(it.overPaise)}" }
      add(AdviceLevel.BAD, "${warns.size} budget(s) overspent", "Biggest: $topText. Pause or move spending there for the rest of the month.")
    }

    val planned = expenseSum.budgetPaise + investSum.budgetPaise + loanSum.budgetPaise
    if (incomeSum.budgetPaise > 0L && planned > incomeSum.budgetPaise) {
      add(AdviceLevel.BAD, "Plan is bigger than income", "Budgets exceed expected income by ${money(planned - incomeSum.budgetPaise)}. Trim \"want\" budgets first.")
    }

    if (income > 0L) {
      val saved = income - expenseSum.actualPaise
      val target = (income * settings.savingsTargetPct / 100.0).roundToLong()
      if (saved < target) {
        add(AdviceLevel.BAD, "Savings below target", "You kept ${pctText(saved, income)} of income after expenses; target is ${settings.savingsTargetPct}%. Free up ${money(target - saved)} to reach it.")
      }

      val wants = expRows.filter { it.second.sub.needWant == NeedWantType.WANT && it.second.actualPaise > 0L }
        .sortedByDescending { it.second.actualPaise }
      val wantSum = wants.sumOf { it.second.actualPaise }
      val wantLimit = (income * settings.wantsLimitPct / 100.0).roundToLong()
      if (wantSum > wantLimit) {
        val topWants = wants.take(3).joinToString(", ") { "${it.first} › ${it.second.sub.name} ${money(it.second.actualPaise)}" }
        add(AdviceLevel.WARN, "High \"want\" spending", "Wants are ${pctText(wantSum, income)} of income (limit ${settings.wantsLimitPct}%). Largest: $topWants. Cutting ${money(wantSum - wantLimit)} gets you inside the limit.")
      } else if (wants.isNotEmpty()) {
        val first = wants.first()
        val cut20 = (first.second.actualPaise * 0.2).roundToLong()
        add(AdviceLevel.GOOD, "\"Want\" spending in control", "${pctText(wantSum, income)} of income. Trimming ${first.first} › ${first.second.sub.name} by 20% would free ${money(cut20)}.")
      }

      if (investSum.actualPaise < target && saved > investSum.actualPaise) {
        val avail = minOf(target, saved) - investSum.actualPaise
        add(AdviceLevel.WARN, "Put more of your surplus to work", "Invested ${money(investSum.actualPaise)} this month against a ${settings.savingsTargetPct}% target of ${money(target)}. Up to ${money(avail)} more is available from what you did not spend.")
      }
      if (investSum.actualPaise >= target && target > 0L) {
        add(AdviceLevel.GOOD, "Investing on target", "${pctText(investSum.actualPaise, income)} of income invested this month.")
      }

      val debtOut = loanSum.actualPaise + expRows.filter { it.second.sub.paysLoan || it.first.equals("EMI", ignoreCase = true) }
        .sumOf { it.second.actualPaise }
      if (debtOut * 10L > income * 4L) {
        add(AdviceLevel.BAD, "Heavy loan outflow", "Loan and EMI payments are ${pctText(debtOut, income)} of income. Avoid new loans until this is under 40%.")
      }
    }

    val needMonths = listOf(0, 1, 2).map { offset ->
      BudgetEngine.monthRows(snapshot, ym.minusMonths(offset.toLong()))
        .filter { it.category.type == CategoryType.EXPENSE }
        .flatMap { it.subs }
        .filter { it.sub.needWant == NeedWantType.NEED }
        .sumOf { it.actualPaise }
    }.filter { it > 0L }

    if (needMonths.isNotEmpty()) {
      val avgNeed = needMonths.sum() / needMonths.size
      val goal = avgNeed * settings.emergencyMonths
      if (nw.cashPaise < goal && avgNeed > 0L) {
        val covered = String.format(java.util.Locale.US, "%.1f", nw.cashPaise.toDouble() / avgNeed.toDouble())
        add(AdviceLevel.WARN, "Build the emergency fund", "Cash covers $covered months of needs; target is ${settings.emergencyMonths}. Add ${money(goal - nw.cashPaise)} before taking on riskier investments.")
      } else if (goal > 0L && nw.cashPaise > (goal * 3L) / 2L) {
        add(AdviceLevel.INFO, "Idle cash", "You hold ${money(nw.cashPaise - goal)} above the ${settings.emergencyMonths}-month fund. Consider moving some into investments that suit your goals and risk.")
      }
    }

    val balances = LedgerEngine.balances(snapshot)
    val cardDue = -snapshot.accounts.filter { it.kind == AccountKind.CREDIT_CARD && it.ownerPersonId == me }
      .sumOf { (balances[it.id] ?: 0L).coerceAtMost(0L) }
    if (cardDue > 0L) {
      add(AdviceLevel.BAD, "Clear credit card dues", "${money(cardDue)} outstanding. Card interest usually costs more than investments earn, so pay this first.")
    }
    if (nw.payablePaise > 0L) {
      add(AdviceLevel.WARN, "Money you owe", "${money(nw.payablePaise)} in total. Repaying costly loans first raises net worth fastest.")
    }
    if (nw.receivablePaise > 0L) {
      val top = nw.dues.firstOrNull { it.creditorId == me }
      if (top != null) {
        val debtorName = snapshot.personMap[top.debtorId]?.name ?: "Someone"
        add(AdviceLevel.INFO, "Money to collect", "${money(nw.receivablePaise)} is owed to you. Largest: $debtorName ${money(top.amountPaise)}.")
      }
    }

    val unbudgeted = expRows.filter { it.second.budgetPaise == 0L && it.second.actualPaise > 0L }
      .sortedByDescending { it.second.actualPaise }
    if (unbudgeted.isNotEmpty()) {
      val names = unbudgeted.take(3).joinToString(", ") { "${it.first} › ${it.second.sub.name}" }
      add(AdviceLevel.INFO, "Spending without a budget", "$names. Set monthly limits in Setup so you get warnings.")
    }

    val prevMonthCutoff = LedgerEngine.monthEndMillis(YearMonth.now().minusMonths(2))
    val stale = nw.holdings.filter { it.valuedAtMillis == null || it.valuedAtMillis < prevMonthCutoff }
    if (stale.isNotEmpty()) {
      add(AdviceLevel.INFO, "Update investment values", "${stale.take(4).joinToString(", ") { it.sub.name }}: enter today's value so net worth stays accurate.")
    }

    return out
  }
}
