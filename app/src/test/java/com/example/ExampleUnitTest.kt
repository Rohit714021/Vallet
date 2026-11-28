package com.example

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
import com.example.data.local.ValuationEntity
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.data.prefs.VaultSettingsState
import com.example.domain.AdviceEngine
import com.example.domain.BudgetAlertLevel
import com.example.domain.BudgetEngine
import com.example.domain.LedgerEngine
import com.example.domain.PortfolioEngine
import com.example.domain.VaultSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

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
}
