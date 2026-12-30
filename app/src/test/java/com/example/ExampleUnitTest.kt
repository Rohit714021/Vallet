package com.example

import com.example.data.local.AccountEntity
import com.example.data.local.AccountKind
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryType
import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InsuranceType
import com.example.data.local.InvestmentAssetEntity
import com.example.data.local.InvestmentSectorType
import com.example.data.local.LoanAccountEntity
import com.example.data.local.LoanDirection
import com.example.data.local.LoanType
import com.example.data.local.NeedWantType
import com.example.data.local.PersonEntity
import com.example.data.local.PremiumFrequency
import com.example.data.local.RecurrenceFrequency
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.SplitCodec
import com.example.data.local.SplitShare
import com.example.data.local.SubCategoryEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionNature
import com.example.data.local.ValuationEntity
import com.example.data.local.isInvestmentAccount
import com.example.data.local.parseAccountKind
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.data.prefs.VaultSettingsState
import com.example.domain.AdviceEngine
import com.example.domain.BudgetAlertLevel
import com.example.domain.BudgetAlertMonitor
import com.example.domain.BudgetEngine
import com.example.domain.BulkEntryGenerator
import com.example.domain.CalcEvaluationResult
import com.example.domain.ConsoleEngine
import com.example.domain.CsvLedgerCodec
import com.example.domain.DashboardTrendRange
import com.example.domain.LedgerEngine
import com.example.domain.LoanCalculator
import com.example.domain.NormalCalcEngine
import com.example.domain.PortfolioEngine
import com.example.domain.RecurringScheduler
import com.example.domain.SetupConfigCodec
import com.example.domain.SipCalculator
import com.example.domain.VaultSnapshot
import com.example.ui.viewmodel.EntriesFilterState
import com.example.ui.viewmodel.filterEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

  @Test
  fun `yearly recurrence, budget sub-category standard, range report, and category matrices compute accurately`() {
    val zone = ZoneId.of("UTC")
    fun millis(y: Int, m: Int, d: Int, h: Int = 10): Long =
      LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    val yearlyRule = RecurringRuleEntity(
      id = 31L,
      title = "Annual Renewal",
      amountPaise = 2_400_00L,
      subCategoryId = 1002L,
      fromAccountId = 10L,
      personId = 1L,
      frequency = RecurrenceFrequency.YEARLY,
      nextDueTimestamp = millis(2025, 1, 10),
      isActive = true,
    )
    val yRes = RecurringScheduler.materializeDue(yearlyRule, millis(2026, 5, 1), zone)
    assertEquals(2, yRes.transactions.size)
    assertEquals(millis(2025, 1, 10), yRes.transactions[0].timestamp)
    assertEquals(millis(2026, 1, 10), yRes.transactions[1].timestamp)
    assertEquals(millis(2027, 1, 10), yRes.updatedRule.nextDueTimestamp)

    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val slice = AccountEntity(id = 10L, name = "Slice", kind = AccountKind.BANK, ownerPersonId = 1L)
    val demat = AccountEntity(id = 11L, name = "Zerodha", kind = AccountKind.DEMAT, ownerPersonId = 1L)
    val crypto = AccountEntity(id = 12L, name = "CoinDCX", kind = AccountKind.DEMAT, ownerPersonId = 1L)

    val catTransfer = CategoryEntity(id = 100L, name = "Self Transfer", type = CategoryType.TRANSFER, sortOrder = 0)
    val catFood = CategoryEntity(
      id = 101L,
      name = "Food",
      type = CategoryType.EXPENSE,
      sortOrder = 1,
      allocationUsesPercent = true,
      budgetPercent = 25.0,
    )
    val catSalary = CategoryEntity(
      id = 102L,
      name = "Salary",
      type = CategoryType.INCOME,
      sortOrder = 2,
      monthlyBudgetPaise = 100_000_00L,
    )
    val catInv = CategoryEntity(
      id = 103L,
      name = "Investment",
      type = CategoryType.INVESTMENT,
      sortOrder = 3,
      monthlyBudgetPaise = 15_000_00L,
    )

    val subBudget = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Budget")
    val subGroceries = SubCategoryEntity(id = 1001L, categoryId = 101L, name = "Groceries", needWant = NeedWantType.NEED)
    val subDine = SubCategoryEntity(id = 1002L, categoryId = 101L, name = "Dine Out", needWant = NeedWantType.WANT)
    val subCorp = SubCategoryEntity(id = 1003L, categoryId = 102L, name = "Corporate", needWant = NeedWantType.NEED)
    val subSip = SubCategoryEntity(id = 1004L, categoryId = 103L, name = "SIP", needWant = NeedWantType.NEED)

    val txBudget = TransactionEntity(
      id = 1L, timestamp = millis(2026, 6, 1), amountPaise = 40_000_00L,
      subCategoryId = 1000L, fromAccountId = 10L, toAccountId = 11L, personId = 1L,
    )
    val txSalary = TransactionEntity(
      id = 2L, timestamp = millis(2026, 6, 2), amountPaise = 90_000_00L,
      subCategoryId = 1003L, toAccountId = 10L, personId = 1L,
    )
    val txGroc = TransactionEntity(
      id = 3L, timestamp = millis(2026, 6, 5), amountPaise = 6_000_00L,
      subCategoryId = 1001L, fromAccountId = 10L, personId = 1L,
    )
    val txDine = TransactionEntity(
      id = 4L, timestamp = millis(2026, 6, 6), amountPaise = 2_000_00L,
      subCategoryId = 1002L, fromAccountId = 10L, personId = 1L,
    )
    val txSip = TransactionEntity(
      id = 5L, timestamp = millis(2026, 6, 10), amountPaise = 10_000_00L,
      subCategoryId = 1004L, fromAccountId = 11L, personId = 1L,
    )
    val txLastYear = TransactionEntity(
      id = 6L, timestamp = millis(2025, 12, 15), amountPaise = 50_000_00L,
      subCategoryId = 1003L, toAccountId = 10L, personId = 1L,
    )

    val snapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(slice, demat, crypto),
      categories = listOf(catTransfer, catFood, catSalary, catInv),
      subCategories = listOf(subBudget, subGroceries, subDine, subCorp, subSip),
      transactions = listOf(txBudget, txSalary, txGroc, txDine, txSip, txLastYear),
      recurringRules = listOf(yearlyRule),
    )

    val fromJune = millis(2026, 6, 1, 0)
    val toJune = millis(2026, 6, 30, 23)
    val report = BudgetEngine.rangeReport(snapshot, fromJune, toJune, VaultSettingsState(savingsTargetPct = 20), zone)

    assertEquals(40_000_00L, report.plannedBudgetPaise)
    assertEquals(8_000_00L, report.plannedToSavePaise) // 20% of 40,000 planned budget
    assertEquals(82_000_00L, report.actualSavedPaise) // 90,000 income - 8,000 expense
    assertEquals(90_000_00L, report.incomeActualPaise)
    assertEquals(8_000_00L, report.expenseActualPaise)

    val expRow = report.expenseTable.first { it.category.id == 101L }
    assertEquals(10_000_00L, expRow.allocatedPaise) // 25% of 40,000 planned budget
    assertEquals(80.0, expRow.allocatedPct, 0.01) // 8,000 / 10,000 = 80%

    val expWn = report.wantNeedByType.first { it.type == CategoryType.EXPENSE }
    assertEquals(75.0, expWn.needPct, 0.01)
    assertEquals(25.0, expWn.wantPct, 0.01)

    val mMatrix = BudgetEngine.monthlyCategoryMatrix(snapshot, 2026, zone)
    assertEquals(82_000_00L, mMatrix.savedByMonthPaise[5]) // June index 5

    val yMatrix = BudgetEngine.yearlyCategoryMatrix(snapshot, zone)
    assertEquals(listOf(2025, 2026), yMatrix.years)
    assertEquals(50_000_00L, yMatrix.savedByYearPaise[2025])
    assertEquals(82_000_00L, yMatrix.savedByYearPaise[2026])

    val rangedCsv = CsvLedgerCodec.buildCsv(snapshot, fromJune, toJune)
    assertTrue(rangedCsv.contains("Groceries"))
    assertTrue(!rangedCsv.contains("2025-12-15"))

    val json = SetupConfigCodec.encode(snapshot, VaultSettingsState(savingsTargetPct = 25))
    val decoded = SetupConfigCodec.decode(json)!!
    assertEquals(25, decoded.savingsTargetPct)
    assertEquals(3, decoded.accounts.size)
    assertTrue(decoded.accounts.any { it.kind == AccountKind.DEMAT })
    assertTrue(decoded.categories.first { it.id == 101L }.allocationUsesPercent)
    assertEquals(RecurrenceFrequency.YEARLY, decoded.recurringRules.first().frequency)
  }

  @Test
  fun `widget reports left this month or zero when monthly budget is unset`() {
    val zone = ZoneId.of("UTC")
    fun millis(y: Int, m: Int, d: Int, h: Int = 10): Long =
      LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val slice = AccountEntity(id = 10L, name = "Slice", kind = AccountKind.BANK, ownerPersonId = 1L)
    val catFood = CategoryEntity(id = 100L, name = "Food", type = CategoryType.EXPENSE, monthlyBudgetPaise = 0L)
    val catSelf = CategoryEntity(id = 101L, name = "Self", type = CategoryType.TRANSFER)
    val subFood = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Groceries", monthlyBudgetPaise = 0L)
    val subBudget = SubCategoryEntity(id = 1001L, categoryId = 101L, name = "Budget")

    val txSpend = TransactionEntity(
      id = 1L,
      timestamp = millis(2026, 8, 12),
      amountPaise = 3_500_00L,
      subCategoryId = 1000L,
      fromAccountId = 10L,
      personId = 1L,
    )
    val noBudgetSnapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(slice),
      categories = listOf(catFood, catSelf),
      subCategories = listOf(subFood, subBudget),
      transactions = listOf(txSpend),
    )

    val noBudgetMetrics = BudgetEngine.todayWidgetMetrics(noBudgetSnapshot, millis(2026, 8, 12, 18), zone)
    assertEquals(0L, noBudgetMetrics.monthlyBudgetPaise)
    assertEquals(0L, noBudgetMetrics.leftThisMonthPaise)

    val withBudgetTxSnapshot = noBudgetSnapshot.copy(
      transactions = noBudgetSnapshot.transactions + TransactionEntity(
        id = 2L,
        timestamp = millis(2026, 8, 1),
        amountPaise = 20_000_00L,
        subCategoryId = 1001L,
        fromAccountId = 10L,
        toAccountId = 10L,
        personId = 1L,
      ),
    )
    val withBudgetMetrics = BudgetEngine.todayWidgetMetrics(withBudgetTxSnapshot, millis(2026, 8, 12, 18), zone)
    assertEquals(20_000_00L, withBudgetMetrics.monthlyBudgetPaise)
    assertEquals(3_500_00L, withBudgetMetrics.spentThisMonthPaise)
    assertEquals(16_500_00L, withBudgetMetrics.leftThisMonthPaise)

    val overspentSnapshot = withBudgetTxSnapshot.copy(
      transactions = withBudgetTxSnapshot.transactions + TransactionEntity(
        id = 3L,
        timestamp = millis(2026, 8, 15),
        amountPaise = 18_000_00L,
        subCategoryId = 1000L,
        fromAccountId = 10L,
        personId = 1L,
      ),
    )
    val overspentMetrics = BudgetEngine.todayWidgetMetrics(overspentSnapshot, millis(2026, 8, 15, 19), zone)
    assertEquals(-1_500_00L, overspentMetrics.leftThisMonthPaise)
  }

  @Test
  fun `breakdown time series buckets weekly for single month and monthly for multi-month ranges`() {
    val zone = ZoneId.of("UTC")
    fun millis(y: Int, m: Int, d: Int, h: Int = 10): Long =
      LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val slice = AccountEntity(id = 10L, name = "Slice", kind = AccountKind.BANK, ownerPersonId = 1L)
    val catFood = CategoryEntity(id = 100L, name = "Food", type = CategoryType.EXPENSE)
    val catSalary = CategoryEntity(id = 101L, name = "Salary", type = CategoryType.INCOME)
    val subFood = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Dining")
    val subSalary = SubCategoryEntity(id = 1001L, categoryId = 101L, name = "Payroll")

    val snapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(slice),
      categories = listOf(catFood, catSalary),
      subCategories = listOf(subFood, subSalary),
      transactions = listOf(
        TransactionEntity(id = 1L, timestamp = millis(2026, 7, 2), amountPaise = 1_000_00L, subCategoryId = 1000L, fromAccountId = 10L, personId = 1L),
        TransactionEntity(id = 2L, timestamp = millis(2026, 7, 16), amountPaise = 2_500_00L, subCategoryId = 1000L, fromAccountId = 10L, personId = 1L),
        TransactionEntity(id = 3L, timestamp = millis(2026, 8, 1), amountPaise = 60_000_00L, subCategoryId = 1001L, toAccountId = 10L, personId = 1L),
        TransactionEntity(id = 4L, timestamp = millis(2026, 9, 1), amountPaise = 70_000_00L, subCategoryId = 1001L, toAccountId = 10L, personId = 1L),
      ),
    )

    val julyExp = BudgetEngine.breakdownTimeSeries(
      snapshot = snapshot,
      fromMillis = millis(2026, 7, 1, 0),
      toMillis = millis(2026, 7, 31, 23),
      type = CategoryType.EXPENSE,
      rangeTargetPaise = 10_000_00L,
      zone = zone,
    )
    assertEquals(5, julyExp.size)
    assertEquals("W1", julyExp[0].label)
    assertEquals(1_000_00L, julyExp[0].actualPaise)
    assertEquals(2_500_00L, julyExp[2].actualPaise)
    assertEquals(2_000_00L, julyExp[0].targetPaise)

    val q3Income = BudgetEngine.breakdownTimeSeries(
      snapshot = snapshot,
      fromMillis = millis(2026, 7, 1, 0),
      toMillis = millis(2026, 9, 30, 23),
      type = CategoryType.INCOME,
      rangeTargetPaise = 180_000_00L,
      zone = zone,
    )
    assertEquals(3, q3Income.size)
    assertEquals(0L, q3Income[0].actualPaise)
    assertEquals(60_000_00L, q3Income[1].actualPaise)
    assertEquals(70_000_00L, q3Income[2].actualPaise)
    assertEquals(60_000_00L, q3Income[0].targetPaise)
  }

  @Test
  fun `budget vs actual summary computes under over counts headroom excess and zero budget defaults`() {
    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val slice = AccountEntity(id = 10L, name = "Slice", kind = AccountKind.BANK, ownerPersonId = 1L)

    val catFood = CategoryEntity(id = 100L, name = "Food", type = CategoryType.EXPENSE, monthlyBudgetPaise = 10_000_00L, sortOrder = 0)
    val catRent = CategoryEntity(id = 101L, name = "Rent", type = CategoryType.EXPENSE, monthlyBudgetPaise = 10_000_00L, sortOrder = 1)
    val catUnset = CategoryEntity(id = 102L, name = "Misc", type = CategoryType.EXPENSE, monthlyBudgetPaise = 0L, sortOrder = 2)
    val catInv = CategoryEntity(id = 103L, name = "Investment", type = CategoryType.INVESTMENT, monthlyBudgetPaise = 5_000_00L, sortOrder = 3)
    val catSalary = CategoryEntity(id = 104L, name = "Salary", type = CategoryType.INCOME, monthlyBudgetPaise = 50_000_00L, sortOrder = 4)

    val subFood = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Groceries", monthlyBudgetPaise = 0L)
    val subRent = SubCategoryEntity(id = 1001L, categoryId = 101L, name = "House", monthlyBudgetPaise = 0L)
    val subUnset = SubCategoryEntity(id = 1002L, categoryId = 102L, name = "Other", monthlyBudgetPaise = 0L)
    val subInv = SubCategoryEntity(id = 1003L, categoryId = 103L, name = "SIP", monthlyBudgetPaise = 0L)
    val subSalary = SubCategoryEntity(id = 1004L, categoryId = 104L, name = "Monthly", monthlyBudgetPaise = 0L)

    val zone = ZoneId.of("UTC")
    val ts = LocalDateTime.of(2026, 12, 5, 10, 0).atZone(zone).toInstant().toEpochMilli()

    val snapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(slice),
      categories = listOf(catFood, catRent, catUnset, catInv, catSalary),
      subCategories = listOf(subFood, subRent, subUnset, subInv, subSalary),
      transactions = listOf(
        // Food: actual 6,000 vs budget 10,000 -> under by 4,000 (60%)
        TransactionEntity(id = 1L, timestamp = ts, amountPaise = 6_000_00L, subCategoryId = 1000L, fromAccountId = 10L, personId = 1L),
        // Rent: actual 12,500 vs budget 10,000 -> over by 2,500 (125%)
        TransactionEntity(id = 2L, timestamp = ts, amountPaise = 12_500_00L, subCategoryId = 1001L, fromAccountId = 10L, personId = 1L),
        // Unset Misc: actual 0, budget defaults to 0
        // Inv: actual 5,000 vs budget 5,000 -> under/at budget (headroom 0, 100%)
        TransactionEntity(id = 3L, timestamp = ts, amountPaise = 5_000_00L, subCategoryId = 1003L, fromAccountId = 10L, personId = 1L),
        // Salary income should be excluded from BudgetVsActual outflow list
        TransactionEntity(id = 4L, timestamp = ts, amountPaise = 80_000_00L, subCategoryId = 1004L, toAccountId = 10L, personId = 1L),
      ),
    )

    val rows = BudgetEngine.monthRows(snapshot, YearMonth.of(2026, 12))
    val bva = BudgetEngine.budgetVsActualSummary(rows)

    // Outflows include Expense + Investment (+ Loan), not Income
    assertEquals(4, bva.items.size)
    assertTrue(bva.items.none { it.category.id == 104L })

    val foodItem = bva.items.first { it.category.id == 100L }
    assertEquals(60.0, foodItem.pctOfBudget, 0.01)
    assertEquals(false, foodItem.isOverBudget)

    val rentItem = bva.items.first { it.category.id == 101L }
    assertEquals(125.0, rentItem.pctOfBudget, 0.01)
    assertEquals(true, rentItem.isOverBudget)

    val unsetItem = bva.items.first { it.category.id == 102L }
    assertEquals(0L, unsetItem.budgetPaise)
    assertEquals(0L, unsetItem.actualPaise)
    assertEquals(0.0, unsetItem.pctOfBudget, 0.01)
    assertEquals(false, unsetItem.isOverBudget)

    // Total outflow budget = 25,000; under headroom = 4,000 (16%); over excess = 2,500 (10%)
    assertEquals(2, bva.underBudgetCount) // Food & Inv
    assertEquals(1, bva.overBudgetCount) // Rent
    assertEquals(16.0, bva.underBudgetPct, 0.01)
    assertEquals(10.0, bva.overBudgetPct, 0.01)
  }

  @Test
  fun `currency formatter caps percentages above 100 as greater than 100 percent`() {
    assertEquals("0%", CurrencyFormatter.formatPercent(0.0))
    assertEquals("45%", CurrencyFormatter.formatPercent(45.2))
    assertEquals("100%", CurrencyFormatter.formatPercent(100.0))
    assertEquals(">100%", CurrencyFormatter.formatPercent(100.1))
    assertEquals(">100%", CurrencyFormatter.formatPercent(245.8, decimals = 1))
    assertEquals(">100%", CurrencyFormatter.formatPercent(100.6, decimals = 0))
    assertEquals(">100%", CurrencyFormatter.formatPercent(part = 15_000_00L, whole = 10_000_00L))
    assertEquals("50%", CurrencyFormatter.formatPercent(part = 5_000_00L, whole = 10_000_00L))
    assertEquals("—", CurrencyFormatter.formatPercent(part = 5_000_00L, whole = 0L, zeroFallback = "—"))
  }

  @Test
  fun `entry hud computes hdfc emergency fund card due emi and savings targets`() {
    val zone = ZoneId.of("UTC")
    val ts = LocalDateTime.of(2026, 12, 10, 12, 0).atZone(zone).toInstant().toEpochMilli()
    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val hdfc = AccountEntity(id = 10L, name = "HDFC Bank", kind = AccountKind.BANK, ownerPersonId = 1L, openingBalancePaise = 300_000_00L)
    val slice = AccountEntity(id = 11L, name = "Slice", kind = AccountKind.BANK, ownerPersonId = 1L, openingBalancePaise = 20_000_00L)
    val card = AccountEntity(id = 12L, name = "Slice Card", kind = AccountKind.CREDIT_CARD, ownerPersonId = 1L, openingBalancePaise = -10_000_00L)

    val catBudget = CategoryEntity(id = 100L, name = "Self Transfer", type = CategoryType.TRANSFER)
    val subBudget = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Budget")
    val catEmi = CategoryEntity(id = 101L, name = "EMI", type = CategoryType.EXPENSE)
    val subEmi = SubCategoryEntity(id = 1001L, categoryId = 101L, name = "Interest", needWant = NeedWantType.NEED)
    val catFood = CategoryEntity(id = 102L, name = "Food", type = CategoryType.EXPENSE)
    val subFood = SubCategoryEntity(id = 1002L, categoryId = 102L, name = "Groceries", monthlyBudgetPaise = 5_000_00L, needWant = NeedWantType.NEED)
    val catSal = CategoryEntity(id = 103L, name = "Salary", type = CategoryType.INCOME)
    val subSal = SubCategoryEntity(id = 1003L, categoryId = 103L, name = "Corporate")

    val snapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(hdfc, slice, card),
      categories = listOf(catBudget, catEmi, catFood, catSal),
      subCategories = listOf(subBudget, subEmi, subFood, subSal),
      transactions = listOf(
        TransactionEntity(id = 1L, timestamp = ts, amountPaise = 50_000_00L, subCategoryId = 1000L, fromAccountId = 10L, toAccountId = 11L, personId = 1L),
        TransactionEntity(id = 2L, timestamp = ts, amountPaise = 5_000_00L, subCategoryId = 1001L, fromAccountId = 11L, personId = 1L),
        TransactionEntity(id = 3L, timestamp = ts, amountPaise = 5_000_00L, subCategoryId = 1002L, fromAccountId = 11L, personId = 1L),
        TransactionEntity(id = 4L, timestamp = ts, amountPaise = 80_000_00L, subCategoryId = 1003L, toAccountId = 11L, personId = 1L),
      ),
    )

    // HDFC balance = 300,000 opening - 50,000 transfer = 250,000
    // Avg need expense = 10,000 * 6 months = 60,000 target -> 250,000 / 60,000 > 100%
    // Monthly budget = 50,000, spent = 10,000 -> left = 40,000, alreadySpent = 20%
    // Card due = 10,000 (20% of 50,000), EMI = 5,000 (10% of 50,000), Saved = 70,000 (>100% of 50,000)
    val hud = BudgetEngine.computeEntryLiveMetrics(
      snapshot = snapshot,
      ym = YearMonth.of(2026, 12),
      selectedSubId = 1002L,
      draftTx = null,
      fallbackAmountPaise = 0L,
      editingTxId = null,
      settings = VaultSettingsState(emergencyMonths = 6, savingsTargetPct = 20),
    )
    assertEquals(50_000_00L, hud.monthlyBudgetPaise)
    assertEquals(40_000_00L, hud.monthlyLeftPaise)
    assertEquals(20.0, hud.alreadySpentPct, 0.01)
    assertEquals(250_000_00L, hud.hdfcEmergencyFundPaise)
    assertEquals(">100%", CurrencyFormatter.formatPercent(hud.hdfcEmergencyPct))
    assertEquals(10_000_00L, hud.cardDuePaise)
    assertEquals(20.0, hud.cardDuePct, 0.01)
    assertEquals(5_000_00L, hud.emiPaise)
    assertEquals(10.0, hud.emiPct, 0.01)
    assertEquals(5_000_00L, hud.subSpentBeforePaise)
    assertEquals(5_000_00L, hud.subPlannedPaise)
  }

  @Test
  fun `recurring scheduler supports reminder-only mode and auto-deactivates after endTimestamp`() {
    val zone = ZoneId.of("UTC")
    fun ms(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 9, 0).atZone(zone).toInstant().toEpochMilli()

    val reminderRule = RecurringRuleEntity(
      id = 5L,
      title = "Pay Electricity",
      frequency = RecurrenceFrequency.MONTHLY,
      subCategoryId = 100L,
      fromAccountId = 10L,
      personId = 1L,
      amountPaise = 2_000_00L,
      nextDueTimestamp = ms(2026, 1, 10),
      endTimestamp = ms(2026, 3, 15),
      isReminderOnly = true,
      isActive = true,
    )
    val res = RecurringScheduler.materializeDue(reminderRule, nowMillis = ms(2026, 4, 1), zoneId = zone)
    assertTrue(res.transactions.isEmpty())
    assertEquals(3, res.dueTimestamps.size) // Jan 10, Feb 10, Mar 10
    assertEquals(false, res.updatedRule.isActive)
    assertEquals(ms(2026, 4, 10), res.updatedRule.nextDueTimestamp)
  }

  @Test
  fun `bulk entry generator logs past or future occurrences independently with null recurringRuleId`() {
    val zone = ZoneId.of("UTC")
    fun ms(y: Int, m: Int, d: Int, h: Int = 9) = LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    val template = TransactionEntity(
      id = 99L,
      timestamp = 0L,
      amountPaise = 5_000_00L,
      subCategoryId = 1002L,
      fromAccountId = 10L,
      personId = 1L,
      note = "SIP Installment",
      recurringRuleId = 77L,
    )
    val txs = BulkEntryGenerator.generateTransactions(
      fromMillis = ms(2025, 1, 31, 9),
      toMillis = ms(2025, 5, 1, 9),
      frequency = RecurrenceFrequency.MONTHLY,
      template = template,
      zoneId = zone,
    )
    // Jan 31, Feb 28, Mar 31, Apr 30
    assertEquals(4, txs.size)
    assertTrue(txs.all { it.id == 0L && it.recurringRuleId == null && it.amountPaise == 5_000_00L })
    assertEquals(ms(2025, 1, 31, 9), txs[0].timestamp)
    assertEquals(ms(2025, 2, 28, 9), txs[1].timestamp)
    assertEquals(ms(2025, 3, 31, 9), txs[2].timestamp)
    assertEquals(ms(2025, 4, 30, 9), txs[3].timestamp)
  }

  @Test
  fun `currency formatter displays two decimal places by default across currencies`() {
    assertEquals("₹1,25,000.00", CurrencyFormatter.formatPaise(125_000_00L, VaultCurrency.INR))
    assertEquals("₹0.00", CurrencyFormatter.formatPaise(0L, VaultCurrency.INR))
    assertEquals("₹1,25,000.50", CurrencyFormatter.formatPaise(125_000_50L, VaultCurrency.INR))
    assertEquals("$500.00", CurrencyFormatter.formatPaise(50_000L, VaultCurrency.USD))
  }

  @Test
  fun `yearly net worth trend from 2022 computes cumulative year-end snapshots`() {
    val zone = ZoneId.systemDefault()
    fun ms(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 12, 0).atZone(zone).toInstant().toEpochMilli()

    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val slice = AccountEntity(id = 10L, name = "Slice", kind = AccountKind.BANK, ownerPersonId = 1L, openingBalancePaise = 10_000_00L)
    val catSal = CategoryEntity(id = 100L, name = "Salary", type = CategoryType.INCOME)
    val subSal = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Corporate")

    val snapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(slice),
      categories = listOf(catSal),
      subCategories = listOf(subSal),
      transactions = listOf(
        TransactionEntity(id = 1L, timestamp = ms(2022, 6, 15), amountPaise = 20_000_00L, subCategoryId = 1000L, toAccountId = 10L, personId = 1L),
        TransactionEntity(id = 2L, timestamp = ms(2023, 5, 10), amountPaise = 30_000_00L, subCategoryId = 1000L, toAccountId = 10L, personId = 1L),
        TransactionEntity(id = 3L, timestamp = ms(2024, 8, 20), amountPaise = 40_000_00L, subCategoryId = 1000L, toAccountId = 10L, personId = 1L),
      ),
    )

    assertEquals(30_000_00L, PortfolioEngine.netWorth(snapshot, LedgerEngine.monthEndMillis(YearMonth.of(2022, 12))).netWorthPaise)
    assertEquals(60_000_00L, PortfolioEngine.netWorth(snapshot, LedgerEngine.monthEndMillis(YearMonth.of(2023, 12))).netWorthPaise)
    assertEquals(100_000_00L, PortfolioEngine.netWorth(snapshot, LedgerEngine.monthEndMillis(YearMonth.of(2024, 12))).netWorthPaise)
  }

  @Test
  fun `dashboard uses previous month income as active month income display`() {
    val zone = ZoneId.of("UTC")
    fun ms(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 12, 0).atZone(zone).toInstant().toEpochMilli()

    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val bank = AccountEntity(id = 10L, name = "HDFC", kind = AccountKind.BANK, ownerPersonId = 1L)
    val catInc = CategoryEntity(id = 100L, name = "Salary", type = CategoryType.INCOME)
    val subSal = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Paycheck")
    val snapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(bank),
      categories = listOf(catInc),
      subCategories = listOf(subSal),
      transactions = listOf(
        TransactionEntity(id = 1L, timestamp = ms(2026, 4, 28), amountPaise = 85_000_00L, subCategoryId = 1000L, toAccountId = 10L, personId = 1L),
        TransactionEntity(id = 2L, timestamp = ms(2026, 5, 29), amountPaise = 92_500_00L, subCategoryId = 1000L, toAccountId = 10L, personId = 1L),
      ),
    )

    val mayPrevReport = BudgetEngine.previousMonthReport(snapshot, YearMonth.of(2026, 5), VaultSettingsState(), zone)
    assertEquals(85_000_00L, mayPrevReport.incomeActualPaise)
    val junePrevReport = BudgetEngine.previousMonthReport(snapshot, YearMonth.of(2026, 6), VaultSettingsState(), zone)
    assertEquals(92_500_00L, junePrevReport.incomeActualPaise)
  }

  @Test
  fun `entries filter supports category and sub category independently and together`() {
    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val bank = AccountEntity(id = 10L, name = "HDFC", kind = AccountKind.BANK, ownerPersonId = 1L)
    val catFood = CategoryEntity(id = 1L, name = "Food", type = CategoryType.EXPENSE)
    val catTravel = CategoryEntity(id = 2L, name = "Travel", type = CategoryType.EXPENSE)
    val subLunch = SubCategoryEntity(id = 11L, categoryId = 1L, name = "Lunch")
    val subSnacks = SubCategoryEntity(id = 12L, categoryId = 1L, name = "Snacks")
    val subCab = SubCategoryEntity(id = 21L, categoryId = 2L, name = "Cab")

    val tx1 = TransactionEntity(id = 101L, timestamp = 1_000L, amountPaise = 200_00L, subCategoryId = 11L, fromAccountId = 10L, personId = 1L)
    val tx2 = TransactionEntity(id = 102L, timestamp = 2_000L, amountPaise = 50_00L, subCategoryId = 12L, fromAccountId = 10L, personId = 1L)
    val tx3 = TransactionEntity(id = 103L, timestamp = 3_000L, amountPaise = 300_00L, subCategoryId = 21L, fromAccountId = 10L, personId = 1L)

    val snapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(bank),
      categories = listOf(catFood, catTravel),
      subCategories = listOf(subLunch, subSnacks, subCab),
      transactions = listOf(tx1, tx2, tx3),
    )

    val byCat = filterEntries(snapshot, EntriesFilterState(categoryId = 1L))
    assertEquals(listOf(101L, 102L), byCat.map { it.id })

    val bySub = filterEntries(snapshot, EntriesFilterState(subCategoryId = 12L))
    assertEquals(listOf(102L), bySub.map { it.id })

    val byBoth = filterEntries(snapshot, EntriesFilterState(categoryId = 2L, subCategoryId = 21L))
    assertEquals(listOf(103L), byBoth.map { it.id })
  }

  @Test
  fun `investment self transfer tracks SIP interest generated profit without overdraft or double counting`() {
    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val bank = AccountEntity(id = 10L, name = "HDFC Bank", kind = AccountKind.BANK, ownerPersonId = 1L, openingBalancePaise = 50_000_00L)
    val sipAcc = AccountEntity(id = 11L, name = "SBI SIP", kind = AccountKind.EQUITIES, ownerPersonId = 1L, openingBalancePaise = 0L)
    val catInv = CategoryEntity(id = 100L, name = "Investments", type = CategoryType.INVESTMENT)
    val subSip = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "SIP")

    val investTx = TransactionEntity(
      id = 1L,
      timestamp = 1_000L,
      amountPaise = 10_000_00L,
      subCategoryId = 1000L,
      fromAccountId = 10L,
      toAccountId = 11L,
      personId = 1L,
      loanDirection = LoanDirection.GIVE,
    )

    val snapInvestedOnly = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(bank, sipAcc),
      categories = listOf(catInv),
      subCategories = listOf(subSip),
      transactions = listOf(investTx),
    )

    assertNull(LedgerEngine.validate(snapInvestedOnly, investTx))
    val nwAfterInvest = PortfolioEngine.netWorth(snapInvestedOnly)
    assertEquals(40_000_00L, nwAfterInvest.cashPaise)
    assertEquals(10_000_00L, nwAfterInvest.investmentsPaise)
    assertEquals(50_000_00L, nwAfterInvest.netWorthPaise) // no double counting
    assertEquals(10_000_00L, BudgetEngine.counted(snapInvestedOnly, investTx))

    // Now withdraw Rs 12,500 (> Rs 10,000 invested -> +25.00% interest generated)
    val withdrawTx = TransactionEntity(
      id = 2L,
      timestamp = 2_000L,
      amountPaise = 12_500_00L,
      subCategoryId = 1000L,
      fromAccountId = 11L,
      toAccountId = 10L,
      personId = 1L,
      loanDirection = LoanDirection.GET,
    )
    val snapWithProfit = snapInvestedOnly.copy(transactions = listOf(investTx, withdrawTx))
    assertEquals(0L, BudgetEngine.counted(snapWithProfit, withdrawTx))
    assertTrue(LedgerEngine.isInvestmentWithdrawal(snapWithProfit, withdrawTx))

    val nwProfit = PortfolioEngine.netWorth(snapWithProfit)
    assertEquals(52_500_00L, nwProfit.cashPaise)
    assertEquals(0L, nwProfit.investmentsPaise)
    assertEquals(0L, nwProfit.cardAndOverdraftPaise) // profit withdrawal must never create overdraft debt
    assertEquals(52_500_00L, nwProfit.netWorthPaise)

    val holding = nwProfit.accountHoldings.first { it.account.id == 11L }
    assertTrue(holding.isProfit)
    assertFalse(holding.isLoss)
    assertEquals(2_500_00L, holding.pnlPaise)
    assertEquals(25.0, holding.returnPct ?: 0.0, 0.01)
    assertEquals("+25.00%", CurrencyFormatter.formatPercent(holding.returnPct!!, decimals = 2, showPlus = true))
  }

  @Test
  fun `investment self transfer loss and CSV round trip work accurately`() {
    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val bank = AccountEntity(id = 10L, name = "ICICI", kind = AccountKind.BANK, ownerPersonId = 1L, openingBalancePaise = 20_000_00L)
    val crypto = AccountEntity(id = 12L, name = "CoinDCX", kind = AccountKind.DEMAT, ownerPersonId = 1L)
    val catInv = CategoryEntity(id = 100L, name = "Investment", type = CategoryType.INVESTMENT)
    val subCrypto = SubCategoryEntity(id = 1001L, categoryId = 100L, name = "Bitcoin")

    val buy = TransactionEntity(
      id = 1L,
      timestamp = 1_700_000_000_000L,
      amountPaise = 10_000_00L,
      subCategoryId = 1001L,
      fromAccountId = 10L,
      toAccountId = 12L,
      personId = 1L,
      loanDirection = LoanDirection.GIVE,
    )
    val sellAtLoss = TransactionEntity(
      id = 2L,
      timestamp = 1_700_100_000_000L,
      amountPaise = 8_000_00L,
      subCategoryId = 1001L,
      fromAccountId = 12L,
      toAccountId = 10L,
      personId = 1L,
      loanDirection = LoanDirection.GET,
    )
    val snapshot = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(bank, crypto),
      categories = listOf(catInv),
      subCategories = listOf(subCrypto),
      transactions = listOf(buy, sellAtLoss),
    )

    val holding = PortfolioEngine.investmentAccountHoldings(snapshot).first { it.account.id == 12L }
    assertTrue(holding.isLoss)
    assertFalse(holding.isProfit)
    assertEquals(-2_000_00L, holding.pnlPaise)
    assertEquals(-20.0, holding.returnPct ?: 0.0, 0.01)
    assertEquals("-20.00%", CurrencyFormatter.formatPercent(holding.returnPct!!, decimals = 2, showPlus = true))

    // Verify CSV preserves both From/To and Take out direction
    val csv = CsvLedgerCodec.buildCsv(snapshot)
    val preview = CsvLedgerCodec.prepareImport(csv, snapshot.copy(transactions = emptyList()), "inv.csv")
    assertEquals(2, preview.parsedEntries.size)
    assertEquals(LoanDirection.GIVE, preview.parsedEntries[0].loanDirection)
    assertEquals("ICICI", preview.parsedEntries[0].fromAccountName)
    assertEquals("CoinDCX", preview.parsedEntries[0].toAccountName)
    assertEquals(LoanDirection.GET, preview.parsedEntries[1].loanDirection)
    assertEquals("CoinDCX", preview.parsedEntries[1].fromAccountName)
    assertEquals("ICICI", preview.parsedEntries[1].toAccountName)
  }

  @Test
  fun `account kinds parse legacy values and expose all 10 types`() {
    assertEquals(10, AccountKind.entries.size)
    assertEquals(AccountKind.WALLET, parseAccountKind("CASH"))
    assertEquals(AccountKind.DEMAT, parseAccountKind("CRYPTO"))
    assertEquals(AccountKind.EQUITIES, parseAccountKind("INVESTMENT"))
    assertEquals(AccountKind.GOVT_DEPOSITS, parseAccountKind("GOVT_DEPOSITS"))
    assertTrue(AccountKind.REAL_ESTATE.isInvestmentAccount())
    assertTrue(AccountKind.COMMODITIES.isInvestmentAccount())
    assertFalse(AccountKind.LOAN.isInvestmentAccount())
  }

  @Test
  fun `entity summaries separate non-loan investment profit and holdings from loan entity statistics`() {
    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val growwEntity = PersonEntity(id = 2L, name = "Groww", isSelf = false, isLoanEntity = false)
    val lenderEntity = PersonEntity(id = 3L, name = "HDFC Loan", isSelf = false, isLoanEntity = true)

    val myBank = AccountEntity(id = 10L, name = "Main Bank", kind = AccountKind.BANK, ownerPersonId = 1L, openingBalancePaise = 100_000_00L)
    val growwEquities = AccountEntity(id = 11L, name = "Groww Stocks", kind = AccountKind.EQUITIES, ownerPersonId = 2L)

    val catInv = CategoryEntity(id = 100L, name = "Investment", type = CategoryType.INVESTMENT)
    val subMf = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Mutual Funds")
    val catLoan = CategoryEntity(id = 101L, name = "Loans", type = CategoryType.LOAN)
    val subLoan = SubCategoryEntity(id = 1001L, categoryId = 101L, name = "Salary Loan")

    val snapshot = VaultSnapshot(
      persons = listOf(me, growwEntity, lenderEntity),
      accounts = listOf(myBank, growwEquities),
      categories = listOf(catInv, catLoan),
      subCategories = listOf(subMf, subLoan),
      transactions = listOf(
        TransactionEntity(
          id = 1L, timestamp = 1_000L, amountPaise = 20_000_00L,
          subCategoryId = 1000L, fromAccountId = 10L, toAccountId = 11L, personId = 1L,
          loanDirection = LoanDirection.GIVE,
        ),
        TransactionEntity(
          id = 2L, timestamp = 2_000L, amountPaise = 25_000_00L,
          subCategoryId = 1000L, fromAccountId = 11L, toAccountId = 10L, personId = 1L,
          loanDirection = LoanDirection.GET,
        ),
        TransactionEntity(
          id = 3L, timestamp = 3_000L, amountPaise = 50_000_00L,
          subCategoryId = 1001L, toAccountId = 10L, personId = 1L,
          loanDirection = LoanDirection.GET, loanPersonId = 3L,
        ),
        TransactionEntity(
          id = 4L, timestamp = 4_000L, amountPaise = 20_000_00L,
          subCategoryId = 1001L, fromAccountId = 10L, personId = 1L,
          loanDirection = LoanDirection.GIVE, loanPersonId = 3L,
        ),
      ),
    )

    val invSummaries = PortfolioEngine.entityInvestmentSummaries(snapshot)
    assertEquals(1, invSummaries.size)
    assertEquals(2L, invSummaries.first().entity.id)
    assertEquals(20_000_00L, invSummaries.first().putInPaise)
    assertEquals(25_000_00L, invSummaries.first().gotBackPaise)
    assertEquals(5_000_00L, invSummaries.first().profitPaise)

    val loanSummaries = PortfolioEngine.entityLoanSummaries(snapshot)
    assertEquals(1, loanSummaries.size)
    val hdfcLoan = loanSummaries.first()
    assertEquals(3L, hdfcLoan.entity.id)
    assertEquals(50_000_00L, hdfcLoan.principalBorrowedPaise)
    assertEquals(-30_000_00L, hdfcLoan.netOutstandingPaise) // You owe 30,000
    assertEquals(40.0, hdfcLoan.repaymentProgressPct, 0.01)
    assertFalse(hdfcLoan.isSettled)
  }

  @Test
  fun `normal calculator evaluates parentheses percent and reports syntax or zero division errors`() {
    val okRes = NormalCalcEngine.evaluate("(100+200)*10%")
    assertTrue(okRes is CalcEvaluationResult.Value)
    assertEquals("30", (okRes as CalcEvaluationResult.Value).formatted)

    val errIncomplete = NormalCalcEngine.evaluate("12+")
    assertTrue(errIncomplete is CalcEvaluationResult.Error)

    val errDivZero = NormalCalcEngine.evaluate("10/0")
    assertTrue(errDivZero is CalcEvaluationResult.Error)
  }

  @Test
  fun `console engine asset deltas sector allocation and ROI compute accurately`() {
    val eqAsset = InvestmentAssetEntity(
      id = 1L,
      name = "Nifty 50 Index",
      sectorType = InvestmentSectorType.EQUITIES,
      initialPrincipalPaise = 50_000_00L,
      currentValuePaise = 50_000_00L,
    )
    val bought = ConsoleEngine.applyAssetDelta(eqAsset, TransactionNature.BUY, 10_000_00L)
    assertEquals(60_000_00L, bought.currentValuePaise)
    val contributed = ConsoleEngine.applyAssetDelta(bought, TransactionNature.CONTRIBUTION, 5_000_00L)
    assertEquals(65_000_00L, contributed.currentValuePaise)
    val sold = ConsoleEngine.applyAssetDelta(contributed, TransactionNature.SELL, 15_000_00L)
    assertEquals(50_000_00L, sold.currentValuePaise)
    val redeemed = ConsoleEngine.applyAssetDelta(sold, TransactionNature.REDEMPTION, 5_000_00L)
    assertEquals(45_000_00L, redeemed.currentValuePaise)
    // Dividend does not reduce asset valuation
    val div = ConsoleEngine.applyAssetDelta(redeemed, TransactionNature.DIVIDEND, 2_000_00L)
    assertEquals(45_000_00L, div.currentValuePaise)
    // Revert redemption restores value
    val reverted = ConsoleEngine.applyAssetDelta(div, TransactionNature.REDEMPTION, 5_000_00L, revert = true)
    assertEquals(50_000_00L, reverted.currentValuePaise)

    val goldAsset = InvestmentAssetEntity(
      id = 2L,
      name = "Sovereign Gold",
      sectorType = InvestmentSectorType.COMMODITIES_GOLD,
      initialPrincipalPaise = 40_000_00L,
      currentValuePaise = 50_000_00L,
    )
    val eqValued = eqAsset.copy(currentValuePaise = 50_000_00L)
    val catInv = CategoryEntity(id = 100L, name = "Investment", type = CategoryType.INVESTMENT)
    val subMf = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "MF")
    val txDiv = TransactionEntity(
      id = 1L, timestamp = 1_000L, amountPaise = 5_000_00L, subCategoryId = 1000L,
      personId = 1L, linkedAssetId = 1L, transactionNature = TransactionNature.DIVIDEND,
    )
    val summary = ConsoleEngine.summarize(
      VaultSnapshot(
        categories = listOf(catInv),
        subCategories = listOf(subMf),
        transactions = listOf(txDiv),
        investmentAssets = listOf(eqValued, goldAsset),
      ),
    )
    assertEquals(100_000_00L, summary.totalInvestmentValuePaise)
    assertEquals(90_000_00L, summary.totalInvestmentContributedPaise)
    assertEquals(15_000_00L, summary.totalInvestmentGainPaise) // +5k div +10k gold
    assertEquals(16.67, summary.overallInvestmentRoiPct, 0.05)
    assertEquals(2, summary.sectorAllocations.size)
    assertEquals(100.0, summary.sectorAllocations.sumOf { it.allocationPct }, 0.01)
  }

  @Test
  fun `console engine loan EMI principal reduces and closes loan while interest leaves balance unchanged`() {
    val zone = ZoneId.of("UTC")
    val startMs = LocalDateTime.of(2026, 1, 5, 9, 0).atZone(zone).toInstant().toEpochMilli()
    val loan = LoanAccountEntity(
      id = 1L,
      name = "Home Loan",
      loanType = LoanType.HOME_LOAN,
      totalSanctionedPaise = 100_000_00L,
      currentOutstandingPaise = 10_000_00L,
      interestRate = 8.5,
      tenureMonths = 24,
      startDate = startMs,
      emiAmountPaise = 5_000_00L,
    )
    val afterInterest = ConsoleEngine.applyLoanDelta(loan, TransactionNature.EMI_INTEREST, 2_000_00L)
    assertEquals(10_000_00L, afterInterest.currentOutstandingPaise)
    assertFalse(afterInterest.isClosed)

    val afterPartial = ConsoleEngine.applyLoanDelta(afterInterest, TransactionNature.EMI_PRINCIPAL, 6_000_00L)
    assertEquals(4_000_00L, afterPartial.currentOutstandingPaise)
    assertFalse(afterPartial.isClosed)

    val closed = ConsoleEngine.applyLoanDelta(afterPartial, TransactionNature.EMI_PRINCIPAL, 4_000_00L)
    assertEquals(0L, closed.currentOutstandingPaise)
    assertTrue(closed.isClosed)

    // Reverting payment reopens the loan
    val reopened = ConsoleEngine.applyLoanDelta(closed, TransactionNature.EMI_PRINCIPAL, 4_000_00L, revert = true)
    assertEquals(4_000_00L, reopened.currentOutstandingPaise)
    assertFalse(reopened.isClosed)

    val nowMs = LocalDateTime.of(2026, 2, 1, 10, 0).atZone(zone).toInstant().toEpochMilli()
    val nextEmi = ConsoleEngine.nextEmiDueDate(startMs, 24, isClosed = false, nowMillis = nowMs, zone = zone)
    val expectedNext = LocalDateTime.of(2026, 2, 5, 9, 0).atZone(zone).toInstant().toEpochMilli()
    assertEquals(expectedNext, nextEmi)
    assertNull(ConsoleEngine.nextEmiDueDate(startMs, 24, isClosed = true, nowMillis = nowMs, zone = zone))
  }

  @Test
  fun `console engine insurance due dates annualized premium and payment shifting work accurately`() {
    val zone = ZoneId.of("UTC")
    val baseDue = LocalDateTime.of(2026, 1, 31, 9, 0).atZone(zone).toInstant().toEpochMilli()
    val expectedMonthly = LocalDateTime.of(2026, 2, 28, 9, 0).atZone(zone).toInstant().toEpochMilli()
    val expectedQuarterly = LocalDateTime.of(2026, 4, 30, 9, 0).atZone(zone).toInstant().toEpochMilli()
    val expectedHalf = LocalDateTime.of(2026, 7, 31, 9, 0).atZone(zone).toInstant().toEpochMilli()
    val expectedAnnually = LocalDateTime.of(2027, 1, 31, 9, 0).atZone(zone).toInstant().toEpochMilli()

    assertEquals(expectedMonthly, ConsoleEngine.nextPremiumDueDate(baseDue, PremiumFrequency.MONTHLY, zone))
    assertEquals(expectedQuarterly, ConsoleEngine.nextPremiumDueDate(baseDue, PremiumFrequency.QUARTERLY, zone))
    assertEquals(expectedHalf, ConsoleEngine.nextPremiumDueDate(baseDue, PremiumFrequency.HALF_YEARLY, zone))
    assertEquals(expectedAnnually, ConsoleEngine.nextPremiumDueDate(baseDue, PremiumFrequency.ANNUALLY, zone))
    assertEquals(baseDue, ConsoleEngine.nextPremiumDueDate(baseDue, PremiumFrequency.ONE_TIME, zone))

    val policy = InsurancePolicyEntity(
      id = 1L,
      policyName = "Family Floater",
      insuranceType = InsuranceType.HEALTH,
      sumAssuredPaise = 1_000_000_00L,
      premiumAmountPaise = 5_000_00L,
      premiumFrequency = PremiumFrequency.QUARTERLY,
      dueDate = baseDue,
    )
    assertEquals(20_000_00L, ConsoleEngine.annualizedPremiumPaise(policy))
    val payTs = LocalDateTime.of(2026, 1, 30, 12, 0).atZone(zone).toInstant().toEpochMilli()
    val updated = ConsoleEngine.applyInsurancePayment(policy, payTs, zone)
    assertEquals(payTs, updated.lastPaidDate)
    assertEquals(expectedQuarterly, updated.dueDate)
  }

  @Test
  fun `portfolio net worth integrates console assets and loan debt for live and historical replay`() {
    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val bank = AccountEntity(id = 10L, name = "HDFC", kind = AccountKind.BANK, ownerPersonId = 1L, openingBalancePaise = 100_000_00L)
    val catInv = CategoryEntity(id = 100L, name = "Investment", type = CategoryType.INVESTMENT)
    val subSip = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "SIP")
    val catLoan = CategoryEntity(id = 101L, name = "Loan", type = CategoryType.LOAN)
    val subEmi = SubCategoryEntity(id = 1001L, categoryId = 101L, name = "EMI")

    val asset = InvestmentAssetEntity(
      id = 1L,
      name = "Index Fund",
      setupDate = 1_000L,
      initialPrincipalPaise = 20_000_00L,
      currentValuePaise = 42_000_00L, // e.g., 20k initial + 10k buy + 12k market appreciation
    )
    val loan = LoanAccountEntity(
      id = 2L,
      name = "Car Loan",
      startDate = 1_000L,
      totalSanctionedPaise = 50_000_00L,
      currentOutstandingPaise = 35_000_00L, // 50k sanctioned - 15k principal paid
    )
    val buyTx = TransactionEntity(
      id = 1L, timestamp = 2_000L, amountPaise = 10_000_00L, subCategoryId = 1000L,
      fromAccountId = 10L, personId = 1L, loanDirection = LoanDirection.GIVE,
      linkedAssetId = 1L, transactionNature = TransactionNature.BUY,
    )
    val emiTx = TransactionEntity(
      id = 2L, timestamp = 3_000L, amountPaise = 15_000_00L, subCategoryId = 1001L,
      fromAccountId = 10L, personId = 1L, loanDirection = LoanDirection.GIVE,
      linkedLoanId = 2L, transactionNature = TransactionNature.EMI_PRINCIPAL,
    )
    val snap = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(bank),
      categories = listOf(catInv, catLoan),
      subCategories = listOf(subSip, subEmi),
      transactions = listOf(buyTx, emiTx),
      investmentAssets = listOf(asset),
      loanAccounts = listOf(loan),
    )

    // Live netWorth uses stored currentValue & currentOutstanding directly
    val liveNw = PortfolioEngine.netWorth(snap, asOfMillis = null)
    assertEquals(75_000_00L, liveNw.cashPaise) // 100k - 10k - 15k
    assertEquals(42_000_00L, liveNw.consoleInvestmentsPaise)
    assertEquals(35_000_00L, liveNw.consoleLoanDebtPaise)
    assertEquals(82_000_00L, liveNw.netWorthPaise) // 75k + 42k - 35k

    // Historical replay at t=2_500L (after buy, before EMI)
    val midNw = PortfolioEngine.netWorth(snap, asOfMillis = 2_500L)
    assertEquals(90_000_00L, midNw.cashPaise)
    assertEquals(30_000_00L, midNw.consoleInvestmentsPaise) // 20k initial + 10k buy
    assertEquals(50_000_00L, midNw.consoleLoanDebtPaise) // 50k before EMI
    assertEquals(70_000_00L, midNw.netWorthPaise) // 90k + 30k - 50k
  }

  @Test
  fun `insurance category ledger budget csv and setup config backup round trip`() {
    val me = PersonEntity(id = 1L, name = "Me", isSelf = true)
    val bank = AccountEntity(id = 10L, name = "HDFC", kind = AccountKind.BANK, ownerPersonId = 1L, openingBalancePaise = 50_000_00L)
    val catIns = CategoryEntity(id = 100L, name = "Insurance", type = CategoryType.INSURANCE)
    val subHealth = SubCategoryEntity(id = 1000L, categoryId = 100L, name = "Health Cover", monthlyBudgetPaise = 2_000_00L)
    val premTx = TransactionEntity(
      id = 1L, timestamp = 1_700_000_000_000L, amountPaise = 1_500_00L, subCategoryId = 1000L,
      fromAccountId = 10L, personId = 1L, note = "Annual Health", linkedInsuranceId = 5L,
      transactionNature = TransactionNature.PREMIUM_PAYMENT,
    )
    val snap = VaultSnapshot(
      persons = listOf(me),
      accounts = listOf(bank),
      categories = listOf(catIns),
      subCategories = listOf(subHealth),
      transactions = listOf(premTx),
      investmentAssets = listOf(InvestmentAssetEntity(id = 1L, name = "PPF", sectorType = InvestmentSectorType.GOVT_DEPOSIT_EPF, initialPrincipalPaise = 10_000_00L, currentValuePaise = 11_000_00L)),
      loanAccounts = listOf(LoanAccountEntity(id = 2L, name = "Bike Loan", loanType = LoanType.VEHICLE_LOAN, totalSanctionedPaise = 80_000_00L, currentOutstandingPaise = 40_000_00L)),
      insurancePolicies = listOf(InsurancePolicyEntity(id = 5L, policyName = "HDFC Ergo", insuranceType = InsuranceType.HEALTH, sumAssuredPaise = 500_000_00L, premiumAmountPaise = 1_500_00L)),
    )

    assertNull(LedgerEngine.validate(snap, premTx))
    assertEquals(48_500_00L, LedgerEngine.balances(snap)[10L])
    val totals = BudgetEngine.totals(BudgetEngine.monthRows(snap, YearMonth.of(2023, 11)))
    assertEquals(1_500_00L, totals[CategoryType.INSURANCE]?.actualPaise)

    val csv = CsvLedgerCodec.buildCsv(snap)
    val imported = CsvLedgerCodec.prepareImport(csv, snap.copy(transactions = emptyList()), "ins.csv")
    assertEquals(1, imported.parsedEntries.size)
    assertEquals(CategoryType.INSURANCE, imported.parsedEntries.first().categoryType)

    val backupJson = SetupConfigCodec.encode(snap, VaultSettingsState())
    val decoded = SetupConfigCodec.decode(backupJson)!!
    assertEquals(1, decoded.investmentAssets.size)
    assertEquals("PPF", decoded.investmentAssets.first().name)
    assertEquals(1, decoded.loanAccounts.size)
    assertEquals("Bike Loan", decoded.loanAccounts.first().name)
    assertEquals(1, decoded.insurancePolicies.size)
    assertEquals("HDFC Ergo", decoded.insurancePolicies.first().policyName)
  }
}
