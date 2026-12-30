package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    PersonEntity::class,
    AccountEntity::class,
    CategoryEntity::class,
    SubCategoryEntity::class,
    TransactionEntity::class,
    ValuationEntity::class,
    RecurringRuleEntity::class,
    InvestmentAssetEntity::class,
    LoanAccountEntity::class,
    InsurancePolicyEntity::class,
  ],
  version = 8,
  exportSchema = false,
)
@TypeConverters(VaultConverters::class)
abstract class ObsidianDatabase : RoomDatabase() {
  abstract fun personDao(): PersonDao
  abstract fun accountDao(): AccountDao
  abstract fun categoryDao(): CategoryDao
  abstract fun subCategoryDao(): SubCategoryDao
  abstract fun transactionDao(): TransactionDao
  abstract fun valuationDao(): ValuationDao
  abstract fun recurringRuleDao(): RecurringRuleDao
  abstract fun investmentAssetDao(): InvestmentAssetDao
  abstract fun loanAccountDao(): LoanAccountDao
  abstract fun insurancePolicyDao(): InsurancePolicyDao

  companion object {
    const val DATABASE_NAME = "obsidian_vault.db"

    val MIGRATION_3_4 = object : Migration(3, 4) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE transactions ADD COLUMN recurringRuleId INTEGER")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS recurring_rules (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            title TEXT NOT NULL,
            amountPaise INTEGER NOT NULL,
            subCategoryId INTEGER NOT NULL,
            fromAccountId INTEGER,
            toAccountId INTEGER,
            personId INTEGER NOT NULL,
            important INTEGER NOT NULL,
            note TEXT NOT NULL,
            frequency TEXT NOT NULL,
            nextDueTimestamp INTEGER NOT NULL,
            lastRunTimestamp INTEGER,
            isActive INTEGER NOT NULL
          )
          """.trimIndent(),
        )
      }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE categories ADD COLUMN monthlyBudgetPaise INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE categories ADD COLUMN allocationUsesPercent INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE categories ADD COLUMN budgetPercent REAL NOT NULL DEFAULT 0.0")
      }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN endTimestamp INTEGER")
        db.execSQL("ALTER TABLE recurring_rules ADD COLUMN isReminderOnly INTEGER NOT NULL DEFAULT 0")
      }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE persons ADD COLUMN isLoanEntity INTEGER NOT NULL DEFAULT 0")
      }
    }

    val MIGRATION_7_8 = object : Migration(7, 8) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS investment_assets (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            name TEXT NOT NULL,
            sectorType TEXT NOT NULL,
            subType TEXT NOT NULL,
            institution TEXT NOT NULL,
            identifier TEXT,
            setupDate INTEGER NOT NULL,
            initialPrincipalPaise INTEGER NOT NULL,
            currentValuePaise INTEGER NOT NULL,
            units REAL,
            notes TEXT,
            isActive INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS loan_accounts (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            name TEXT NOT NULL,
            loanType TEXT NOT NULL,
            institution TEXT NOT NULL,
            accountNumber TEXT,
            totalSanctionedPaise INTEGER NOT NULL,
            currentOutstandingPaise INTEGER NOT NULL,
            interestRate REAL NOT NULL,
            tenureMonths INTEGER NOT NULL,
            startDate INTEGER NOT NULL,
            emiAmountPaise INTEGER NOT NULL,
            notes TEXT,
            isClosed INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS insurance_policies (
            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            policyName TEXT NOT NULL,
            insuranceType TEXT NOT NULL,
            provider TEXT NOT NULL,
            policyNumber TEXT NOT NULL,
            sumAssuredPaise INTEGER NOT NULL,
            premiumAmountPaise INTEGER NOT NULL,
            premiumFrequency TEXT NOT NULL,
            startDate INTEGER NOT NULL,
            dueDate INTEGER NOT NULL,
            expiryDate INTEGER NOT NULL,
            lastPaidDate INTEGER,
            notes TEXT,
            isActive INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL("ALTER TABLE transactions ADD COLUMN linkedAssetId INTEGER")
        db.execSQL("ALTER TABLE transactions ADD COLUMN linkedLoanId INTEGER")
        db.execSQL("ALTER TABLE transactions ADD COLUMN linkedInsuranceId INTEGER")
        db.execSQL("ALTER TABLE transactions ADD COLUMN transactionNature TEXT")

        val cursor = db.query("SELECT COUNT(*) FROM categories WHERE type = 'INSURANCE'")
        val hasInsuranceCat = cursor.use { if (it.moveToFirst()) it.getLong(0) > 0L else false }
        if (!hasInsuranceCat) {
          val catId = db.insert(
            "categories",
            SQLiteDatabase.CONFLICT_REPLACE,
            ContentValues().apply {
              put("name", "Insurance")
              put("icon", "🛡️")
              put("type", CategoryType.INSURANCE.name)
              put("sortOrder", 5)
              put("monthlyBudgetPaise", 0L)
              put("allocationUsesPercent", 0)
              put("budgetPercent", 0.0)
            },
          )
          db.insert(
            "sub_categories",
            SQLiteDatabase.CONFLICT_REPLACE,
            ContentValues().apply {
              put("categoryId", catId)
              put("name", "Term / Health Policy")
              put("icon", "📋")
              put("monthlyBudgetPaise", 0L)
              put("needWant", NeedWantType.NEED.name)
              put("paysLoan", 0)
              put("openingInvestedPaise", 0L)
              put("sortOrder", 0)
            },
          )
        }
      }
    }

    @Volatile
    private var INSTANCE: ObsidianDatabase? = null

    fun getInstance(context: Context): ObsidianDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
      }
    }

    fun closeAndClearInstance() {
      synchronized(this) {
        INSTANCE?.close()
        INSTANCE = null
      }
    }

    private fun buildDatabase(appContext: Context): ObsidianDatabase {
      return Room.databaseBuilder(appContext, ObsidianDatabase::class.java, DATABASE_NAME)
        .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .addCallback(object : Callback() {
          override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            seedDefaults(db)
          }
        })
        .build()
    }

    fun resetToDefaults(db: SupportSQLiteDatabase) {
      db.beginTransaction()
      try {
        db.execSQL("DELETE FROM investment_assets")
        db.execSQL("DELETE FROM loan_accounts")
        db.execSQL("DELETE FROM insurance_policies")
        db.execSQL("DELETE FROM recurring_rules")
        db.execSQL("DELETE FROM valuations")
        db.execSQL("DELETE FROM transactions")
        db.execSQL("DELETE FROM sub_categories")
        db.execSQL("DELETE FROM categories")
        db.execSQL("DELETE FROM accounts")
        db.execSQL("DELETE FROM persons")
        seedDefaultsInTx(db)
        db.setTransactionSuccessful()
      } finally {
        db.endTransaction()
      }
    }

    fun eraseEntriesOnly(db: SupportSQLiteDatabase) {
      db.beginTransaction()
      try {
        db.execSQL("DELETE FROM valuations")
        db.execSQL("DELETE FROM transactions")
        db.setTransactionSuccessful()
      } finally {
        db.endTransaction()
      }
    }

    fun seedDefaults(db: SupportSQLiteDatabase) {
      db.beginTransaction()
      try {
        seedDefaultsInTx(db)
        db.setTransactionSuccessful()
      } finally {
        db.endTransaction()
      }
    }

    private fun seedDefaultsInTx(db: SupportSQLiteDatabase) {
      db.insert(
        "persons",
        SQLiteDatabase.CONFLICT_REPLACE,
        ContentValues().apply {
          put("name", "Me")
          put("icon", "🙂")
          put("isSelf", 1)
          put("openingDuePaise", 0L)
          put("isLoanEntity", 0)
        },
      )

      // No default accounts seeded; users add accounts from Setup or Entry.

      data class SeedSub(
        val name: String,
        val icon: String,
        val paysLoan: Boolean = false,
      )

      data class SeedCat(
        val name: String,
        val icon: String,
        val type: CategoryType,
        val needWant: NeedWantType,
        val subs: List<SeedSub>,
      )

      val catalog = listOf(
        SeedCat(
          "Transaction", "🔁", CategoryType.TRANSFER, NeedWantType.NEED,
          listOf(SeedSub("Budget", "🎯")),
        ),
        SeedCat(
          "Expense", "💸", CategoryType.EXPENSE, NeedWantType.NEED,
          listOf(SeedSub("Food", "🍽️")),
        ),
        SeedCat(
          "Salary", "💼", CategoryType.INCOME, NeedWantType.NEED,
          listOf(SeedSub("Corporate", "🏢")),
        ),
        SeedCat(
          "Investment", "📈", CategoryType.INVESTMENT, NeedWantType.NEED,
          listOf(SeedSub("Mutual Funds", "💹")),
        ),
        SeedCat(
          "Loans", "🏦", CategoryType.LOAN, NeedWantType.NEED,
          listOf(SeedSub("Salary Loan", "💳")),
        ),
        SeedCat(
          "Insurance", "🛡️", CategoryType.INSURANCE, NeedWantType.NEED,
          listOf(SeedSub("Term / Health Policy", "📋")),
        ),
      )

      catalog.forEachIndexed { catIdx, cat ->
        val catId = db.insert(
          "categories",
          SQLiteDatabase.CONFLICT_REPLACE,
          ContentValues().apply {
            put("name", cat.name)
            put("icon", cat.icon)
            put("type", cat.type.name)
            put("sortOrder", catIdx)
            put("monthlyBudgetPaise", 0L)
            put("allocationUsesPercent", 0)
            put("budgetPercent", 0.0)
          },
        )
        cat.subs.forEachIndexed { subIdx, sub ->
          db.insert(
            "sub_categories",
            SQLiteDatabase.CONFLICT_REPLACE,
            ContentValues().apply {
              put("categoryId", catId)
              put("name", sub.name)
              put("icon", sub.icon)
              put("monthlyBudgetPaise", 0L)
              put("needWant", cat.needWant.name)
              put("paysLoan", if (sub.paysLoan) 1 else 0)
              put("openingInvestedPaise", 0L)
              put("sortOrder", subIdx)
            },
          )
        }
      }
    }
  }
}
