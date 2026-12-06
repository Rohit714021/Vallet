package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class AccountKind(val label: String) {
  BANK("Bank"),
  CASH("Cash"),
  WALLET("Wallet"),
  CREDIT_CARD("Credit card"),
  DEMAT("Demat"),
  CRYPTO("Crypto"),
}

enum class CategoryType(val label: String) {
  EXPENSE("Expense"),
  INCOME("Income"),
  INVESTMENT("Investment"),
  LOAN("Loan"),
  TRANSFER("Self transfer"),
}

enum class NeedWantType(val label: String) {
  NEED("Need"),
  WANT("Want"),
}

enum class LoanDirection(val label: String) {
  GIVE("I gave"),
  GET("I got"),
}

enum class RecurrenceFrequency(val label: String) {
  DAILY("Daily"),
  WEEKLY("Weekly"),
  MONTHLY("Monthly"),
  QUARTERLY("Quarterly"),
  YEARLY("Yearly"),
}

@Serializable
data class SplitShare(
  val personId: Long,
  val amountPaise: Long,
)

@Entity(tableName = "persons")
data class PersonEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val icon: String = "👤",
  val isSelf: Boolean = false,
  /** Positive means they owe you at start; negative means you owe them. */
  val openingDuePaise: Long = 0L,
)

@Entity(tableName = "accounts")
data class AccountEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val icon: String = "🏦",
  val kind: AccountKind = AccountKind.BANK,
  val ownerPersonId: Long,
  /** Negative for opening credit card dues. */
  val openingBalancePaise: Long = 0L,
  val archived: Boolean = false,
)

@Entity(tableName = "categories")
data class CategoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val icon: String = "📁",
  val type: CategoryType = CategoryType.EXPENSE,
  val sortOrder: Int = 0,
  val monthlyBudgetPaise: Long = 0L,
  val allocationUsesPercent: Boolean = false,
  val budgetPercent: Double = 0.0,
)

@Entity(tableName = "sub_categories")
data class SubCategoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val categoryId: Long,
  val name: String,
  val icon: String = "•",
  val monthlyBudgetPaise: Long = 0L,
  val needWant: NeedWantType = NeedWantType.NEED,
  /** True for EMI principal / loan closure sub-categories that pay down a loan. */
  val paysLoan: Boolean = false,
  /** Pre-existing invested amount before using the app. */
  val openingInvestedPaise: Long = 0L,
  val sortOrder: Int = 0,
)

@Entity(tableName = "transactions")
data class TransactionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val timestamp: Long = System.currentTimeMillis(),
  val amountPaise: Long,
  val subCategoryId: Long,
  val fromAccountId: Long? = null,
  val toAccountId: Long? = null,
  val personId: Long,
  val important: Boolean = false,
  val note: String = "",
  val loanDirection: LoanDirection? = null,
  val loanPersonId: Long? = null,
  val splitJson: String? = null,
  val recurringRuleId: Long? = null,
)

@Entity(tableName = "valuations")
data class ValuationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val subCategoryId: Long,
  val valuePaise: Long,
  val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recurring_rules")
data class RecurringRuleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val amountPaise: Long,
  val subCategoryId: Long,
  val fromAccountId: Long? = null,
  val toAccountId: Long? = null,
  val personId: Long,
  val important: Boolean = false,
  val note: String = "",
  val frequency: RecurrenceFrequency = RecurrenceFrequency.MONTHLY,
  val nextDueTimestamp: Long,
  val lastRunTimestamp: Long? = null,
  val isActive: Boolean = true,
  val endTimestamp: Long? = null,
  val isReminderOnly: Boolean = false,
)
