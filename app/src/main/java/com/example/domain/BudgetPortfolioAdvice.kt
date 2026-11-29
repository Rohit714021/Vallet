package com.example.domain

import com.example.data.local.AccountKind
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryType
import com.example.data.local.LoanDirection
import com.example.data.local.NeedWantType
import com.example.data.local.SubCategoryEntity
import com.example.data.local.TransactionEntity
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
)

object BudgetEngine {

  fun counted(snapshot: VaultSnapshot, tx: TransactionEntity): Long {
    val effect = LedgerEngine.effect(snapshot, tx)
    if (effect.type == CategoryType.INVESTMENT && tx.fromAccountId == null) return 0L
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

  fun monthRows(snapshot: VaultSnapshot, ym: YearMonth): List<CategoryBudgetRow> {
    val actuals = actualsBySub(snapshot, ym)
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
      CategoryBudgetRow(
        category = cat,
        subs = subRows,
        budgetPaise = subRows.sumOf { it.budgetPaise },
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
    ).associateWith { type ->
      val matching = rows.filter { it.category.type == type }
      TypeBudgetSummary(
        actualPaise = matching.sumOf { it.actualPaise },
        budgetPaise = matching.sumOf { it.budgetPaise },
      )
    }
  }

  fun level(type: CategoryType, budgetPaise: Long, actualPaise: Long): BudgetAlertLevel {
    if ((type != CategoryType.EXPENSE && type != CategoryType.LOAN) || budgetPaise <= 0L) {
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
      if (type != CategoryType.EXPENSE && type != CategoryType.INVESTMENT && type != CategoryType.LOAN) continue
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

    val monthlyBudget = expSummary.budgetPaise + loanSummary.budgetPaise
    val monthlySpentBefore = expSummary.actualPaise + loanSummary.actualPaise
    val daysInMonth = ym.lengthOfMonth().coerceAtLeast(1)
    val dailyBudget = monthlyBudget / daysInMonth

    val selectedSub = selectedSubId?.let { snapshot.subCategoryMap[it] }
    val selectedCat = selectedSub?.let { snapshot.categoryMap[it.categoryId] }
    val selectedType = selectedCat?.type

    val txCounted = when {
      draftTx != null && (selectedType == CategoryType.EXPENSE || selectedType == CategoryType.LOAN) ->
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
    val projectedMonthlyPct = if (monthlyBudget > 0L) {
      ((monthlySpentBefore + txCounted) * 100.0) / monthlyBudget
    } else 0.0

    val txSubPct = if (subPlanned > 0L && txCounted > 0L) {
      (txCounted * 100.0) / subPlanned
    } else 0.0
    val projectedSubPct = if (subPlanned > 0L) {
      ((subSpentBefore + txCounted) * 100.0) / subPlanned
    } else 0.0

    val monthlyOver = (monthlySpentBefore + txCounted) - monthlyBudget
    val subOver = (subSpentBefore + txCounted) - subPlanned
    val monthlyAlert = level(CategoryType.EXPENSE, monthlyBudget, monthlySpentBefore + txCounted)
    val subAlert = if (selectedType != null) {
      level(selectedType, subPlanned, subSpentBefore + txCounted)
    } else BudgetAlertLevel.NONE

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
    val monthlyBudget = expBudget + loanBudget
    val dailyBudget = monthlyBudget / currentYm.lengthOfMonth().coerceAtLeast(1)

    val spentToday = snapshot.transactions
      .filter { tx -> Instant.ofEpochMilli(tx.timestamp).atZone(zone).toLocalDate() == today }
      .sumOf { tx ->
        val type = LedgerEngine.typeOf(snapshot, tx.subCategoryId)
        if (type == CategoryType.EXPENSE || type == CategoryType.LOAN) counted(snapshot, tx) else 0L
      }

    val starredCount = snapshot.transactions.count { tx ->
      tx.important && YearMonth.from(Instant.ofEpochMilli(tx.timestamp).atZone(zone)) == currentYm
    }

    return TodayWidgetMetrics(
      dailyBudgetPaise = dailyBudget,
      spentTodayPaise = spentToday,
      leftTodayPaise = dailyBudget - spentToday,
      starredCountThisMonth = starredCount,
    )
  }
}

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
)

object PortfolioEngine {

  fun holdings(snapshot: VaultSnapshot, asOfMillis: Long? = null): List<InvestmentHolding> {
    val txns = LedgerEngine.upTo(snapshot, asOfMillis)
    val invSubs = snapshot.subCategories.filter {
      snapshot.categoryMap[it.categoryId]?.type == CategoryType.INVESTMENT
    }
    return invSubs.mapNotNull { sub ->
      val flows = txns.filter { it.subCategoryId == sub.id }.map { tx ->
        tx.timestamp to if (tx.fromAccountId != null) tx.amountPaise else -tx.amountPaise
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

  fun netWorth(snapshot: VaultSnapshot, asOfMillis: Long? = null): NetWorthSummary {
    val me = snapshot.selfPerson?.id ?: 0L
    val balances = LedgerEngine.balances(snapshot, asOfMillis)
    val myAccounts = snapshot.accounts.filter { it.ownerPersonId == me }
    val cash = myAccounts.sumOf { acc -> (balances[acc.id] ?: 0L).coerceAtLeast(0L) }
    val cardAndOverdraft = -myAccounts.sumOf { acc -> (balances[acc.id] ?: 0L).coerceAtMost(0L) }

    val holdings = holdings(snapshot, asOfMillis)
    val investments = holdings.sumOf { it.currentValuePaise }
    val dues = LedgerEngine.dues(snapshot, asOfMillis)
    val receivable = dues.filter { it.creditorId == me }.sumOf { it.amountPaise }
    val payable = dues.filter { it.debtorId == me }.sumOf { it.amountPaise }
    val assets = cash + investments + receivable
    val liabilities = cardAndOverdraft + payable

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
    )
  }
}

object AdviceEngine {

  private fun pctText(part: Long, whole: Long): String =
    if (whole > 0L) "${((part * 100.0) / whole).roundToLong()}%" else "—"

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
