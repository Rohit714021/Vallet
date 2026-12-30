package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable(with = AccountKindSerializer::class)
enum class AccountKind(val label: String) {
  LOAN("Loan"),
  BANK("Bank"),
  CREDIT_CARD("Credit card"),
  WALLET("Wallet"),
  DEMAT("Demat"),
  EQUITIES("Equities"),
  GOVT_DEPOSITS("Govt Deposits"),
  PRIVATE_DEPOSITS("Private Deposits"),
  REAL_ESTATE("Real Estate"),
  COMMODITIES("Commodities"),
}

fun AccountKind.isInvestmentAccount(): Boolean =
  this == AccountKind.DEMAT ||
    this == AccountKind.EQUITIES ||
    this == AccountKind.GOVT_DEPOSITS ||
    this == AccountKind.PRIVATE_DEPOSITS ||
    this == AccountKind.REAL_ESTATE ||
    this == AccountKind.COMMODITIES

enum class CategoryType(val label: String) {
  EXPENSE("Expense"),
  INCOME("Income"),
  INVESTMENT("Investment"),
  LOAN("Loan"),
  INSURANCE("Insurance"),
  TRANSFER("Self transfer"),
}

enum class InvestmentSectorType(val label: String, val icon: String) {
  EQUITIES("Equities", "📈"),
  GOVT_DEPOSIT_EPF("Govt Deposit / EPF", "🏛️"),
  PRIVATE_DEPOSIT_FD("Private Deposit / FD", "🏦"),
  REAL_ESTATE("Real Estate", "🏠"),
  COMMODITIES_GOLD("Commodities / Gold", "🪙"),
  ALTERNATIVES("Alternatives", "💎"),
}

enum class LoanType(val label: String, val icon: String) {
  HOME_LOAN("Home Loan", "🏠"),
  VEHICLE_LOAN("Vehicle Loan", "🚗"),
  PERSONAL_LOAN("Personal Loan", "💳"),
  EDUCATION_LOAN("Education Loan", "🎓"),
  CREDIT_CARD_EMI("Credit Card EMI", "🧾"),
  OTHER("Other Loan", "🏦"),
}

enum class InsuranceType(val label: String, val icon: String) {
  HEALTH("Health", "🏥"),
  TERM_LIFE("Term Life", "🛡️"),
  LIFE_ENDOWMENT("Life Endowment", "🌱"),
  MOTOR("Motor", "🚘"),
  PROPERTY("Property", "🏠"),
  CRITICAL_ILLNESS("Critical Illness", "🩺"),
}

enum class PremiumFrequency(val label: String) {
  MONTHLY("Monthly"),
  QUARTERLY("Quarterly"),
  HALF_YEARLY("Half-Yearly"),
  ANNUALLY("Annually"),
  ONE_TIME("One-Time"),
}

enum class TransactionNature(val label: String) {
  BUY("Buy"),
  CONTRIBUTION("Contribution"),
  SELL("Sell"),
  REDEMPTION("Redemption"),
  DIVIDEND("Dividend"),
  INTEREST("Interest"),
  EMI_PRINCIPAL("EMI Principal"),
  EMI_INTEREST("EMI Interest"),
  PREMIUM_PAYMENT("Premium Payment"),
  VALUE_UPDATE("Value Update"),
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
  val isLoanEntity: Boolean = false,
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
  val linkedAssetId: Long? = null,
  val linkedLoanId: Long? = null,
  val linkedInsuranceId: Long? = null,
  val transactionNature: TransactionNature? = null,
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

@Entity(tableName = "investment_assets")
data class InvestmentAssetEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val sectorType: InvestmentSectorType = InvestmentSectorType.EQUITIES,
  val subType: String = "Mutual Fund",
  val institution: String = "",
  val identifier: String? = null,
  val setupDate: Long = System.currentTimeMillis(),
  val initialPrincipalPaise: Long = 0L,
  val currentValuePaise: Long = 0L,
  val units: Double? = null,
  val notes: String? = null,
  val isActive: Boolean = true,
)

@Entity(tableName = "loan_accounts")
data class LoanAccountEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val loanType: LoanType = LoanType.PERSONAL_LOAN,
  val institution: String = "",
  val accountNumber: String? = null,
  val totalSanctionedPaise: Long = 0L,
  val currentOutstandingPaise: Long = 0L,
  val interestRate: Double = 0.0,
  val tenureMonths: Int = 12,
  val startDate: Long = System.currentTimeMillis(),
  val emiAmountPaise: Long = 0L,
  val notes: String? = null,
  val isClosed: Boolean = false,
)

@Entity(tableName = "insurance_policies")
data class InsurancePolicyEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val policyName: String,
  val insuranceType: InsuranceType = InsuranceType.HEALTH,
  val provider: String = "",
  val policyNumber: String = "",
  val sumAssuredPaise: Long = 0L,
  val premiumAmountPaise: Long = 0L,
  val premiumFrequency: PremiumFrequency = PremiumFrequency.ANNUALLY,
  val startDate: Long = System.currentTimeMillis(),
  val dueDate: Long = System.currentTimeMillis(),
  val expiryDate: Long = System.currentTimeMillis(),
  val lastPaidDate: Long? = null,
  val notes: String? = null,
  val isActive: Boolean = true,
)
