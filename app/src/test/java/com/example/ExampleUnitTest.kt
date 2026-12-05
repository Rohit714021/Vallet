package com.example

import com.example.data.local.AccountEntity
import com.example.data.local.AccountKind
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryType
import com.example.data.local.LoanDirection
import com.example.data.local.NeedWantType
import com.example.data.local.PersonEntity
import com.example.data.local.RecurrenceFrequency
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.SplitCodec
import com.example.data.local.SplitShare
import com.example.data.local.SubCategoryEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.ValuationEntity
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.data.prefs.VaultSettingsState
import com.example.domain.AdviceEngine
import com.example.domain.BudgetAlertLevel
import com.example.domain.BudgetAlertMonitor
import com.example.domain.BudgetEngine
import com.example.domain.CalcEvaluationResult
import com.example.domain.CsvLedgerCodec
import com.example.domain.DashboardTrendRange
import com.example.domain.LedgerEngine
import com.example.domain.LoanCalculator
import com.example.domain.NormalCalcEngine
import com.example.domain.PortfolioEngine
import com.example.domain.RecurringScheduler
import com.example.domain.SipCalculator
import com.example.domain.VaultSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class ExampleUnitTest {

  @Test
  fun `ledger balances splits pairwise dues budget alerts and net worth compute accurately`() {
    val me = PersonEntity(id = 1L, name = "Me", icon = "🙂", isSelf = true)
    val rahul = PersonEntity(id = 2L, name = "Rahul", icon = "👤", isSelf = false, openingDuePaise = 0L)
    val icici = AccountEntity(id = 10L, name = "ICICI Bank", kind = AccountKind.BANK, ownerPersonId = 1L, openingBalancePaise = 100_000_00L)
    val slice = AccountEntity(id = 11L, name = "Slice", kind = AccountKind.BANK, ownerPersonId = 1L, openingBalancePaise = 0L)

    val catTransfer = CategoryEntity(id = 100L, name = "Self Transfer", type = CategoryType.TRANSFER)
    val subTransfer = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Bank to Bank")

    val catFood = CategoryEntity(id = 101L, name = "Food", type = CategoryType.EXPENSE)
    val subDineOut = SubCategoryEntity(id = 1001L, categoryId = 101L, name = "Dine Out", monthlyBudgetPaise = 200_00L, needWant = NeedWantType.WANT)

    val catInv = CategoryEntity(id = 102L, name = "Investment", type = CategoryType.INVESTMENT)
    val subSip = SubCategoryEntity(id = 1002L, categoryId = 102L, name = "SIP")

    val catLoan = CategoryEntity(id = 103L, name = "Loans", type = CategoryType.LOAN)
    val subLoan = SubCategoryEntity(id = 1003L, categoryId = 103L, name = "Personal Loan")

    val now = System.currentTimeMillis()
    val equalSplit = LedgerEngine.equalShares(900_00L, 2)
    assertEquals(listOf(450_00L, 450_00L), equalSplit)

    val txTransfer = TransactionEntity(
      id = 1L, timestamp = now, amountPaise = 20_000_00L,
      subCategoryId = 1000L, fromAccountId = 10L, toAccountId = 11L, personId = 1L,
    )
    val txSplitDinner = TransactionEntity(
      id = 2L, timestamp = now, amountPaise = 900_00L,
      subCategoryId = 1001L, fromAccountId = 11L, personId = 1L,
      splitJson = SplitCodec.encode(listOf(SplitShare(1L, 450_00L), SplitShare(2L, 450_00L))),
    )
    val txSip = TransactionEntity(
      id = 3L, timestamp = now, amountPaise = 10_000_00L,
      subCategoryId = 1002L, fromAccountId = 10L, personId = 1L,
    )
    val txBorrow = TransactionEntity(
      id = 4L, timestamp = now, amountPaise = 5_000_00L,
      subCategoryId = 1003L, toAccountId = 11L, personId = 1L,
      loanDirection = LoanDirection.GET, loanPersonId = 2L,
    )

    val snapshot = VaultSnapshot(
      persons = listOf(me, rahul),
      accounts = listOf(icici, slice),
      categories = listOf(catTransfer, catFood, catInv, catLoan),
      subCategories = listOf(subTransfer, subDineOut, subSip, subLoan),
      transactions = listOf(txTransfer, txSplitDinner, txSip, txBorrow),
      valuations = listOf(ValuationEntity(id = 1L, subCategoryId = 1002L, valuePaise = 11_500_00L, timestamp = now + 1000L)),
    )

    val balances = LedgerEngine.balances(snapshot)
    assertEquals(70_000_00L, balances[10L])
    assertEquals(24_100_00L, balances[11L])

    val dues = LedgerEngine.dues(snapshot)
    assertEquals(1, dues.size)
    assertEquals(1L, dues.first().debtorId)
    assertEquals(2L, dues.first().creditorId)
    assertEquals(4_550_00L, dues.first().amountPaise)

    val nw = PortfolioEngine.netWorth(snapshot)
    assertEquals(94_100_00L, nw.cashPaise)
    assertEquals(11_500_00L, nw.investmentsPaise)
    assertEquals(4_550_00L, nw.payablePaise)
    assertEquals(101_050_00L, nw.netWorthPaise)

    val monthRows = BudgetEngine.monthRows(snapshot, YearMonth.now())
    val foodRow = monthRows.first { it.category.id == 101L }
    assertEquals(450_00L, foodRow.actualPaise)
    assertEquals(BudgetAlertLevel.OVER, BudgetEngine.level(CategoryType.EXPENSE, 200_00L, foodRow.actualPaise))

    val advice = AdviceEngine.generate(snapshot, YearMonth.now(), VaultSettingsState())
    assertTrue(advice.isNotEmpty())
  }

  @Test
  fun `currency formatting defaults cleanly to INR`() {
    val formatted = CurrencyFormatter.formatPaise(125_000_00L, VaultCurrency.INR)
    assertTrue(formatted.contains("₹"))
    assertTrue(formatted.contains("1,25,000"))
  }

  @Test
  fun `entry live budget metrics compute monthly daily sub plan percent and overspend`() {
    val me = PersonEntity(id = 1L, name = "Me", icon = "🙂", isSelf = true)
    val icici = AccountEntity(id = 10L, name = "ICICI", kind = AccountKind.BANK, ownerPersonId = 1L)
    val catFood = CategoryEntity(id = 100L, name = "Food", type = CategoryType.EXPENSE)
    val subDine = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Dine Out", monthlyBudgetPaise = 3_000_00L, needWant = NeedWantType.WANT)
    val subRent = SubCategoryEntity(id = 1001L, categoryId = 100L, name = "Rent", monthlyBudgetPaise = 27_000_00L, needWant = NeedWantType.NEED)

    val ym = YearMonth.of(2026, 11) // 30 days -> 30,000 / 30 = 1,000 per day
    val existing = TransactionEntity(
      id = 1L,
      timestamp = ym.atDay(5).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
      amountPaise = 2_000_00L,
      subCategoryId = 1000L,
      fromAccountId = 10L,
      personId = 1L,
    )
    val snapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(icici),
      categories = listOf(catFood),
      subCategories = listOf(subDine, subRent),
      transactions = listOf(existing),
    )

    val draftTx = TransactionEntity(
      id = 0L,
      timestamp = ym.atDay(28).atTime(10, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
      amountPaise = 1_500_00L,
      subCategoryId = 1000L,
      fromAccountId = 10L,
      personId = 1L,
    )

    val metrics = BudgetEngine.computeEntryLiveMetrics(
      snapshot = snapshot,
      ym = ym,
      selectedSubId = 1000L,
      draftTx = draftTx,
      fallbackAmountPaise = 1_500_00L,
      editingTxId = null,
    )

    assertEquals(30_000_00L, metrics.monthlyBudgetPaise)
    assertEquals(1_000_00L, metrics.dailyBudgetPaise)
    assertEquals(3_000_00L, metrics.subPlannedPaise)
    assertEquals(5.0, metrics.txMonthlyPct, 0.01) // 1,500 / 30,000 = 5%
    assertEquals(50.0, metrics.txSubPct, 0.01) // 1,500 / 3,000 = 50%
    assertEquals(BudgetAlertLevel.OVER, metrics.subAlert) // 2,000 + 1,500 = 3,500 > 3,000
    assertEquals(500_00L, metrics.subOverPaise)
  }

  @Test
  fun `recurring scheduler materializes daily weekly monthly catch-up and skips paused rules`() {
    val zone = ZoneId.of("UTC")
    fun millis(y: Int, m: Int, d: Int, h: Int = 9): Long =
      LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    val dailyRule = RecurringRuleEntity(
      id = 7L,
      title = "Morning Coffee",
      amountPaise = 120_00L,
      subCategoryId = 100L,
      fromAccountId = 10L,
      personId = 1L,
      frequency = RecurrenceFrequency.DAILY,
      nextDueTimestamp = millis(2026, 11, 1),
      isActive = true,
    )
    val dailyRes = RecurringScheduler.materializeDue(dailyRule, millis(2026, 11, 3, 18), zone)
    assertEquals(3, dailyRes.transactions.size)
    assertEquals(millis(2026, 11, 1), dailyRes.transactions[0].timestamp)
    assertEquals(millis(2026, 11, 2), dailyRes.transactions[1].timestamp)
    assertEquals(millis(2026, 11, 3), dailyRes.transactions[2].timestamp)
    assertTrue(dailyRes.transactions.all { it.recurringRuleId == 7L && it.note == "Morning Coffee" })
    assertEquals(millis(2026, 11, 4), dailyRes.updatedRule.nextDueTimestamp)
    assertEquals(millis(2026, 11, 3), dailyRes.updatedRule.lastRunTimestamp)

    val weeklyRule = dailyRule.copy(
      id = 8L,
      title = "SIP",
      frequency = RecurrenceFrequency.WEEKLY,
      nextDueTimestamp = millis(2026, 11, 1),
    )
    val weeklyRes = RecurringScheduler.materializeDue(weeklyRule, millis(2026, 11, 10), zone)
    assertEquals(2, weeklyRes.transactions.size)
    assertEquals(millis(2026, 11, 15), weeklyRes.updatedRule.nextDueTimestamp)

    val monthlyRule = dailyRule.copy(
      id = 9L,
      title = "House Rent",
      frequency = RecurrenceFrequency.MONTHLY,
      nextDueTimestamp = millis(2026, 1, 31),
    )
    val monthlyRes = RecurringScheduler.materializeDue(monthlyRule, millis(2026, 3, 15), zone)
    assertEquals(2, monthlyRes.transactions.size)
    assertEquals(millis(2026, 1, 31), monthlyRes.transactions[0].timestamp)
    assertEquals(millis(2026, 2, 28), monthlyRes.transactions[1].timestamp)
    assertEquals(millis(2026, 3, 28), monthlyRes.updatedRule.nextDueTimestamp)

    val pausedRes = RecurringScheduler.materializeDue(dailyRule.copy(isActive = false), millis(2026, 11, 10), zone)
    assertEquals(0, pausedRes.transactions.size)

    val futureNow = millis(2026, 10, 31)
    val triggerRes = RecurringScheduler.triggerNow(dailyRule, futureNow, zone)
    assertEquals(1, triggerRes.transactions.size)
    assertEquals(futureNow, triggerRes.transactions.first().timestamp)
    assertEquals(millis(2026, 11, 1), triggerRes.updatedRule.nextDueTimestamp)
  }

  @Test
  fun `need vs want breakdown computes shares budgets and top drivers`() {
    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val icici = AccountEntity(id = 10L, name = "ICICI", kind = AccountKind.BANK, ownerPersonId = 1L)
    val catRent = CategoryEntity(id = 100L, name = "Rent", type = CategoryType.EXPENSE)
    val catFood = CategoryEntity(id = 101L, name = "Food", type = CategoryType.EXPENSE)
    val subRent = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "House Rent", monthlyBudgetPaise = 15_000_00L, needWant = NeedWantType.NEED)
    val subDine = SubCategoryEntity(id = 1001L, categoryId = 101L, name = "Dine Out", monthlyBudgetPaise = 5_000_00L, needWant = NeedWantType.WANT)

    val ym = YearMonth.of(2026, 11)
    val ts = ym.atDay(10).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val snapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(icici),
      categories = listOf(catRent, catFood),
      subCategories = listOf(subRent, subDine),
      transactions = listOf(
        TransactionEntity(id = 1L, timestamp = ts, amountPaise = 15_000_00L, subCategoryId = 1000L, fromAccountId = 10L, personId = 1L),
        TransactionEntity(id = 2L, timestamp = ts, amountPaise = 5_000_00L, subCategoryId = 1001L, fromAccountId = 10L, personId = 1L),
      ),
    )

    val breakdown = BudgetEngine.needWantBreakdown(BudgetEngine.monthRows(snapshot, ym))
    assertEquals(15_000_00L, breakdown.needActualPaise)
    assertEquals(5_000_00L, breakdown.wantActualPaise)
    assertEquals(20_000_00L, breakdown.totalExpensePaise)
    assertEquals(75.0, breakdown.needPctOfExpense, 0.01)
    assertEquals(25.0, breakdown.wantPctOfExpense, 0.01)
    assertEquals("House Rent", breakdown.topNeeds.first().subRow.sub.name)
    assertEquals("Dine Out", breakdown.topWants.first().subRow.sub.name)
  }

  @Test
  fun `quarterly recurrence advances by 3 months and budget monitor alerts at 80 and 100 percent`() {
    val zone = ZoneId.of("UTC")
    fun millis(y: Int, m: Int, d: Int, h: Int = 9): Long =
      LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    val qRule = RecurringRuleEntity(
      id = 21L,
      title = "Quarterly Insurance",
      amountPaise = 4_500_00L,
      subCategoryId = 1000L,
      fromAccountId = 10L,
      personId = 1L,
      frequency = RecurrenceFrequency.QUARTERLY,
      nextDueTimestamp = millis(2026, 1, 15),
      isActive = true,
    )
    val qRes = RecurringScheduler.materializeDue(qRule, millis(2026, 5, 1), zone)
    assertEquals(2, qRes.transactions.size)
    assertEquals(millis(2026, 1, 15), qRes.transactions[0].timestamp)
    assertEquals(millis(2026, 4, 15), qRes.transactions[1].timestamp)
    assertEquals(millis(2026, 7, 15), qRes.updatedRule.nextDueTimestamp)

    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val icici = AccountEntity(id = 10L, name = "ICICI", kind = AccountKind.BANK, ownerPersonId = 1L)
    val catFood = CategoryEntity(id = 100L, name = "Food", type = CategoryType.EXPENSE)
    val subDine = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Dine Out", monthlyBudgetPaise = 1_000_00L)
    val subSnacks = SubCategoryEntity(id = 1001L, categoryId = 100L, name = "Snacks", monthlyBudgetPaise = 500_00L)

    val ym = YearMonth.of(2026, 11)
    val ts = ym.atDay(12).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val snapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(icici),
      categories = listOf(catFood),
      subCategories = listOf(subDine, subSnacks),
      transactions = listOf(
        TransactionEntity(id = 1L, timestamp = ts, amountPaise = 850_00L, subCategoryId = 1000L, fromAccountId = 10L, personId = 1L),
        TransactionEntity(id = 2L, timestamp = ts, amountPaise = 550_00L, subCategoryId = 1001L, fromAccountId = 10L, personId = 1L),
      ),
    )

    val eval1 = BudgetAlertMonitor.evaluateSubCategoryBudgetAlerts(snapshot, ym, VaultCurrency.INR, emptySet())
    assertEquals(2, eval1.alertsToPost.size)
    assertTrue(eval1.alertsToPost.any { it.subCategoryId == 1000L && it.thresholdPct == 80 })
    assertTrue(eval1.alertsToPost.any { it.subCategoryId == 1001L && it.thresholdPct == 100 })

    // Re-evaluating with already notified keys produces zero duplicate alerts
    val eval2 = BudgetAlertMonitor.evaluateSubCategoryBudgetAlerts(snapshot, ym, VaultCurrency.INR, eval1.updatedNotifiedKeys)
    assertEquals(0, eval2.alertsToPost.size)
  }

  @Test
  fun `normal sip and loan calculators compute accurate values`() {
    val expr = NormalCalcEngine.evaluate("(1200+300)×2÷3-100") as CalcEvaluationResult.Value
    assertEquals(900.0, expr.number, 0.001)
    assertEquals("900", expr.formatted)

    val pctExpr = NormalCalcEngine.evaluate("200+10%") as CalcEvaluationResult.Value
    assertEquals(200.1, pctExpr.number, 0.001)

    val divZero = NormalCalcEngine.evaluate("50÷0")
    assertTrue(divZero is CalcEvaluationResult.Error)

    val sip = SipCalculator.calculate(monthlyInvestmentAmount = 5000.0, annualReturnPct = 12.0, years = 10)
    assertEquals(600_000_00L, sip.investedPaise)
    assertTrue(sip.totalValuePaise > 1_150_000_00L)
    assertEquals(sip.totalValuePaise - sip.investedPaise, sip.estimatedReturnsPaise)

    val loan = LoanCalculator.calculate(principalAmount = 500_000.0, annualInterestRatePct = 9.5, tenureMonths = 60)
    assertEquals(500_000_00L, loan.principalPaise)
    assertTrue(loan.monthlyEmiPaise in 1_049_000L..1_051_000L)
    assertTrue(loan.totalInterestPaise > 125_000_00L)
  }

  @Test
  fun `csv export and historical csv import support round-trip splits loans and external rows`() {
    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val rahul = PersonEntity(id = 2L, name = "Rahul", isSelf = false)
    val icici = AccountEntity(id = 10L, name = "ICICI Bank", kind = AccountKind.BANK, ownerPersonId = 1L)
    val slice = AccountEntity(id = 11L, name = "Slice", kind = AccountKind.BANK, ownerPersonId = 1L)

    val catFood = CategoryEntity(id = 100L, name = "Food", type = CategoryType.EXPENSE)
    val subDine = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Dine Out")
    val catLoan = CategoryEntity(id = 101L, name = "Loans", type = CategoryType.LOAN)
    val subLoan = SubCategoryEntity(id = 1001L, categoryId = 101L, name = "Personal Loan")

    val ts = LocalDateTime.of(2026, 11, 20, 19, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val snapshot = VaultSnapshot(
      persons = listOf(me, rahul),
      accounts = listOf(icici, slice),
      categories = listOf(catFood, catLoan),
      subCategories = listOf(subDine, subLoan),
      transactions = listOf(
        TransactionEntity(
          id = 1L,
          timestamp = ts,
          amountPaise = 900_00L,
          subCategoryId = 1000L,
          fromAccountId = 11L,
          personId = 1L,
          important = true,
          note = "Team dinner, \"special\"",
          splitJson = SplitCodec.encode(listOf(SplitShare(1L, 450_00L), SplitShare(2L, 450_00L))),
        ),
        TransactionEntity(
          id = 2L,
          timestamp = ts + 60_000L,
          amountPaise = 2_500_00L,
          subCategoryId = 1001L,
          toAccountId = 10L,
          personId = 1L,
          note = "Borrowed back",
          loanDirection = LoanDirection.GET,
          loanPersonId = 2L,
        ),
      ),
    )

    val exported = CsvLedgerCodec.buildCsv(snapshot)
    assertTrue(exported.contains("Team dinner, \"\"special\"\""))
    assertTrue(exported.contains("Me: 450; Rahul: 450"))
    assertTrue(exported.contains("I got"))

    // Round-trip against same snapshot detects both as matching duplicates
    val dupPreview = CsvLedgerCodec.prepareImport(exported, snapshot, fileName = "roundtrip.csv")
    assertEquals(2, dupPreview.totalValidCount)
    assertEquals(0, dupPreview.newCount)
    assertEquals(2, dupPreview.duplicateCount)
    assertEquals(0, dupPreview.rowErrors.size)

    // External/historical CSV migration with new bank, person, category, and date formats
    val historicalCsv = """
      Date,Amount,From,To,Category,Sub category,Type,Description,Important,Person
      15/08/2025 09:15,"₹1,250.50",HDFC Bank,,Travel,Train / Flight,Expense,=Ticket booking,Yes,Me
      2025-08-01,75000,,HDFC Bank,Salary,Corporate,Income,August salary,No,Me
      18/08/2025,500,ICICI Bank,Slice,Self Transfer,Bank to Bank,Self transfer,Move,No,Me
    """.trimIndent()

    val histPreview = CsvLedgerCodec.prepareImport(historicalCsv, snapshot, fileName = "history.csv")
    assertEquals(3, histPreview.totalValidCount)
    assertEquals(3, histPreview.newCount)
    assertEquals(0, histPreview.rowErrors.size)
    assertTrue(histPreview.newAccountNames.contains("HDFC Bank"))
    assertEquals("=Ticket booking", histPreview.parsedEntries[0].note)
    assertTrue(histPreview.parsedEntries[0].important)
    assertEquals(1250_50L, histPreview.parsedEntries[0].amountPaise)
    assertEquals(CategoryType.INCOME, histPreview.parsedEntries[1].categoryType)
    assertEquals(CategoryType.TRANSFER, histPreview.parsedEntries[2].categoryType)
  }

  @Test
  fun `spending trend dynamic ranges and today widget metrics compute accurately`() {
    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val icici = AccountEntity(id = 10L, name = "ICICI", kind = AccountKind.BANK, ownerPersonId = 1L)
    val catFood = CategoryEntity(id = 100L, name = "Food", type = CategoryType.EXPENSE)
    val subFood = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Regular", monthlyBudgetPaise = 30_000_00L)
    val catIncome = CategoryEntity(id = 101L, name = "Salary", type = CategoryType.INCOME)
    val subSalary = SubCategoryEntity(id = 1001L, categoryId = 101L, name = "Corporate")

    val zone = ZoneId.of("UTC")
    fun millis(y: Int, m: Int, d: Int, h: Int = 10): Long =
      LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    // Nov 2026 has 30 days -> planned today budget = 30,000 / 30 = 1,000/day
    val txJan = TransactionEntity(
      id = 1L, timestamp = millis(2026, 1, 15), amountPaise = 4_000_00L,
      subCategoryId = 1000L, fromAccountId = 10L, personId = 1L, important = true,
    )
    val txOct = TransactionEntity(
      id = 2L, timestamp = millis(2026, 10, 5), amountPaise = 12_000_00L,
      subCategoryId = 1000L, fromAccountId = 10L, personId = 1L, important = false,
    )
    val txNovEarly = TransactionEntity(
      id = 3L, timestamp = millis(2026, 11, 10), amountPaise = 2_000_00L,
      subCategoryId = 1000L, fromAccountId = 10L, personId = 1L, important = true,
    )
    val txNovToday1 = TransactionEntity(
      id = 4L, timestamp = millis(2026, 11, 28, 9), amountPaise = 600_00L,
      subCategoryId = 1000L, fromAccountId = 10L, personId = 1L, important = true,
    )
    val txNovTodayIncome = TransactionEntity(
      id = 5L, timestamp = millis(2026, 11, 28, 11), amountPaise = 50_000_00L,
      subCategoryId = 1001L, toAccountId = 10L, personId = 1L, important = false,
    )

    val snapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(icici),
      categories = listOf(catFood, catIncome),
      subCategories = listOf(subFood, subSalary),
      transactions = listOf(txJan, txOct, txNovEarly, txNovToday1, txNovTodayIncome),
    )

    val endYm = YearMonth.of(2026, 11)
    val trend3m = BudgetEngine.spendingTrend(snapshot, endYm, DashboardTrendRange.THREE_MONTHS)
    assertEquals(3, trend3m.size)
    assertEquals(12_000_00L, trend3m[1].spentPaise)
    assertEquals(2_600_00L, trend3m[2].spentPaise)
    assertEquals(30_000_00L, trend3m[2].plannedBudgetPaise)

    val trend6m = BudgetEngine.spendingTrend(snapshot, endYm, DashboardTrendRange.SIX_MONTHS)
    assertEquals(6, trend6m.size)

    val trend12m = BudgetEngine.spendingTrend(snapshot, endYm, DashboardTrendRange.TWELVE_MONTHS)
    assertEquals(12, trend12m.size)

    val trendAll = BudgetEngine.spendingTrend(snapshot, endYm, DashboardTrendRange.ALL)
    assertEquals(11, trendAll.size) // Jan 2026 through Nov 2026 inclusive
    assertEquals(4_000_00L, trendAll.first().spentPaise)

    val todayMetrics = BudgetEngine.todayWidgetMetrics(snapshot, millis(2026, 11, 28, 18), zone)
    assertEquals(1_000_00L, todayMetrics.dailyBudgetPaise)
    assertEquals(600_00L, todayMetrics.spentTodayPaise)
    assertEquals(400_00L, todayMetrics.leftTodayPaise)
    assertEquals(2, todayMetrics.starredCountThisMonth) // txNovEarly + txNovToday1 (not txJan)

    // Overspent today yields negative leftTodayPaise
    val overspendSnapshot = snapshot.copy(
      transactions = snapshot.transactions + TransactionEntity(
        id = 6L, timestamp = millis(2026, 11, 28, 20), amountPaise = 700_00L,
        subCategoryId = 1000L, fromAccountId = 10L, personId = 1L, important = true,
      ),
    )
    val overMetrics = BudgetEngine.todayWidgetMetrics(overspendSnapshot, millis(2026, 11, 28, 21), zone)
    assertEquals(1_300_00L, overMetrics.spentTodayPaise)
    assertEquals(-300_00L, overMetrics.leftTodayPaise)
    assertEquals(3, overMetrics.starredCountThisMonth)
  }

  @Test
  fun `currency parser accepts signed unicode symbols and rejects invalid strings`() {
    assertEquals(50_000L, CurrencyFormatter.parseToPaise("+500"))
    assertEquals(-20_050L, CurrencyFormatter.parseToPaise("\u2212200.50"))
    assertEquals(125_025L, CurrencyFormatter.parseToPaise("$1,250.25"))
    assertEquals(9_900L, CurrencyFormatter.parseToPaise("₹ 99"))
    assertEquals(1_500_75L, CurrencyFormatter.parseToPaise("INR 1,500.75"))
    assertNull(CurrencyFormatter.parseToPaise("abc"))
    assertNull(CurrencyFormatter.parseToPaise(""))
  }

  @Test
  fun `loan calculator prepayment reduces tenure and saves interest`() {
    val baseline = LoanCalculator.calculate(principalAmount = 500_000.0, annualInterestRatePct = 9.5, tenureMonths = 60)
    val prepaid = LoanCalculator.calculate(
      principalAmount = 500_000.0,
      annualInterestRatePct = 9.5,
      tenureMonths = 60,
      extraMonthlyPrincipal = 5000.0,
    )
    assertEquals(60, baseline.actualMonths)
    assertEquals(0, baseline.monthsSaved)
    assertEquals(0L, baseline.interestSavedPaise)
    assertTrue(prepaid.actualMonths < 60)
    assertTrue(prepaid.monthsSaved > 0)
    assertTrue(prepaid.interestSavedPaise > 0L)
    assertTrue(prepaid.effectiveMonthlyPayPaise > baseline.monthlyEmiPaise)
  }

  @Test
  fun `sample csv emits valid rows for every sub category and imports cleanly`() {
    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val alex = PersonEntity(id = 2L, name = "Alex", isSelf = false)
    val slice = AccountEntity(id = 10L, name = "Slice", kind = AccountKind.BANK, ownerPersonId = 1L)
    val icici = AccountEntity(id = 11L, name = "ICICI Bank", kind = AccountKind.BANK, ownerPersonId = 1L)

    val catTransfer = CategoryEntity(id = 100L, name = "Self Transfer", type = CategoryType.TRANSFER, sortOrder = 1)
    val catExpense = CategoryEntity(id = 101L, name = "EMI & Food", type = CategoryType.EXPENSE, sortOrder = 2)
    val catIncome = CategoryEntity(id = 102L, name = "Salary", type = CategoryType.INCOME, sortOrder = 3)
    val catInvest = CategoryEntity(id = 103L, name = "Investment", type = CategoryType.INVESTMENT, sortOrder = 4)
    val catLoan = CategoryEntity(id = 104L, name = "Loans", type = CategoryType.LOAN, sortOrder = 5)

    val subs = listOf(
      SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Bank to Bank", sortOrder = 1),
      SubCategoryEntity(id = 1001L, categoryId = 101L, name = "Groceries", sortOrder = 1),
      SubCategoryEntity(id = 1002L, categoryId = 101L, name = "Home EMI", paysLoan = true, sortOrder = 2),
      SubCategoryEntity(id = 1003L, categoryId = 102L, name = "Corporate", sortOrder = 1),
      SubCategoryEntity(id = 1004L, categoryId = 103L, name = "Mutual Fund SIP", sortOrder = 1),
      SubCategoryEntity(id = 1005L, categoryId = 104L, name = "Friend Loan", sortOrder = 1),
      SubCategoryEntity(id = 1006L, categoryId = 104L, name = "Emergency Borrow", sortOrder = 2),
    )

    val snapshot = VaultSnapshot(
      persons = listOf(me, alex),
      accounts = listOf(slice, icici),
      categories = listOf(catTransfer, catExpense, catIncome, catInvest, catLoan),
      subCategories = subs,
      transactions = emptyList(),
    )

    val sampleCsv = CsvLedgerCodec.buildSampleCsv(snapshot)
    subs.forEach { sub ->
      assertTrue("Missing sub-category ${sub.name} in sample CSV", sampleCsv.contains(sub.name))
    }

    val preview = CsvLedgerCodec.prepareImport(sampleCsv, snapshot, fileName = "vault_sample_all_subcategories.csv")
    assertTrue("Expected zero import errors, got: ${preview.rowErrors}", preview.rowErrors.isEmpty())
    assertEquals(subs.size, preview.totalValidCount)
    assertEquals(subs.size, preview.newCount)
    assertTrue(preview.parsedEntries.any { it.categoryType == CategoryType.TRANSFER && it.fromAccountName != it.toAccountName })
    assertTrue(preview.parsedEntries.any { it.categoryType == CategoryType.INCOME && it.toAccountName != null })
    assertTrue(preview.parsedEntries.any { it.categoryType == CategoryType.INVESTMENT && it.fromAccountName != null })
    assertTrue(preview.parsedEntries.any { it.categoryType == CategoryType.LOAN && it.loanDirection == LoanDirection.GIVE })
    assertTrue(preview.parsedEntries.any { it.categoryType == CategoryType.LOAN && it.loanDirection == LoanDirection.GET })
  }
}
