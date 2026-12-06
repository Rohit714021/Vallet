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
  ],
  version = 6,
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
        .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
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
      val meId = db.insert(
        "persons",
        SQLiteDatabase.CONFLICT_REPLACE,
        ContentValues().apply {
          put("name", "Me")
          put("icon", "🙂")
          put("isSelf", 1)
          put("openingDuePaise", 0L)
        },
      )

      fun insertAccount(name: String, icon: String, kind: AccountKind) {
        db.insert(
          "accounts",
          SQLiteDatabase.CONFLICT_REPLACE,
          ContentValues().apply {
            put("name", name)
            put("icon", icon)
            put("kind", kind.name)
            put("ownerPersonId", meId)
            put("openingBalancePaise", 0L)
            put("archived", 0)
          },
        )
      }

      insertAccount("ICICI Bank", "🏦", AccountKind.BANK)
      insertAccount("Slice", "🟣", AccountKind.BANK)
      insertAccount("Cash", "💵", AccountKind.CASH)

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
          "Self Transfer", "🔁", CategoryType.TRANSFER, NeedWantType.NEED,
          listOf(
            SeedSub("Budget", "🎯"),
            SeedSub("Bank to Bank", "🏦"),
            SeedSub("Budget Move", "📒"),
            SeedSub("Wallet Top-Up", "📲"),
            SeedSub("Cash Withdrawal", "🏧"),
            SeedSub("Cash Deposit", "📥"),
            SeedSub("Savings Sweep", "🧹"),
          ),
        ),
        SeedCat(
          "Tax", "🏛️", CategoryType.EXPENSE, NeedWantType.NEED,
          listOf(
            SeedSub("Deductions", "✂️"),
            SeedSub("ITR", "📄"),
            SeedSub("Advance Tax", "🧾"),
            SeedSub("TDS / TCS", "📑"),
            SeedSub("GST / Cess", "🏷️"),
            SeedSub("Professional Tax", "💼"),
          ),
        ),
        SeedCat(
          "EMI", "📆", CategoryType.EXPENSE, NeedWantType.NEED,
          listOf(
            SeedSub("Interest", "📉"),
            SeedSub("Principal", "💰", paysLoan = true),
            SeedSub("Home / Vehicle EMI", "🏠", paysLoan = true),
            SeedSub("Splitwise EMI", "🟠"),
            SeedSub("Loan Closure", "🔒", paysLoan = true),
            SeedSub("Gadget / Card EMI", "📱", paysLoan = true),
          ),
        ),
        SeedCat(
          "Care", "🤝", CategoryType.EXPENSE, NeedWantType.NEED,
          listOf(
            SeedSub("Dependents", "👪"),
            SeedSub("Family", "🏡"),
            SeedSub("Donation", "🎁"),
            SeedSub("Parents Support", "❤️"),
            SeedSub("Child Care", "🧸"),
            SeedSub("Pet Care", "🐶"),
          ),
        ),
        SeedCat(
          "Rent", "🏠", CategoryType.EXPENSE, NeedWantType.NEED,
          listOf(
            SeedSub("House Rent", "🏡"),
            SeedSub("Item Rent", "🔑"),
            SeedSub("Vehicle Rent", "🛵"),
            SeedSub("Employee", "👔"),
            SeedSub("Maintenance Fee", "🏢"),
            SeedSub("Deposit / Brokerage", "📑"),
          ),
        ),
        SeedCat(
          "Food", "🍽️", CategoryType.EXPENSE, NeedWantType.NEED,
          listOf(
            SeedSub("Regular", "🍛"),
            SeedSub("Food", "🍔"),
            SeedSub("Dine Out", "🍴"),
            SeedSub("Drinks", "🥤"),
            SeedSub("Food Order", "📦"),
            SeedSub("Coffee & Snacks", "☕"),
          ),
        ),
        SeedCat(
          "Event", "🎉", CategoryType.EXPENSE, NeedWantType.WANT,
          listOf(
            SeedSub("Event", "🎊"),
            SeedSub("Movies / Shows", "🎬"),
            SeedSub("Occasion", "🎂"),
            SeedSub("Festivals", "🪔"),
            SeedSub("Gifts & Celebrations", "🎁"),
            SeedSub("Concerts & Outings", "🎫"),
          ),
        ),
        SeedCat(
          "Travel", "✈️", CategoryType.EXPENSE, NeedWantType.WANT,
          listOf(
            SeedSub("Fuel Cost", "⛽"),
            SeedSub("Train / Flight", "🚆"),
            SeedSub("Local Transit", "🚌"),
            SeedSub("Trip", "🌍"),
            SeedSub("Transport", "🚚"),
            SeedSub("Hotel & Stays", "🏨"),
          ),
        ),
        SeedCat(
          "Utilities", "💡", CategoryType.EXPENSE, NeedWantType.WANT,
          listOf(
            SeedSub("Electricity / Water", "🚰"),
            SeedSub("Internet / TV", "📶"),
            SeedSub("Subscription", "🔔"),
            SeedSub("Cooking Gas", "🔥"),
            SeedSub("Mobile Recharge", "📱"),
            SeedSub("Cloud & Software", "☁️"),
          ),
        ),
        SeedCat(
          "Medical", "🩺", CategoryType.EXPENSE, NeedWantType.NEED,
          listOf(
            SeedSub("Consultation", "👨‍⚕️"),
            SeedSub("Medicines", "💊"),
            SeedSub("Tests", "🔬"),
            SeedSub("Medical Care", "🏥"),
            SeedSub("Supplements", "🌿"),
            SeedSub("Dental & Vision", "🦷"),
          ),
        ),
        SeedCat(
          "Charges", "💳", CategoryType.EXPENSE, NeedWantType.WANT,
          listOf(
            SeedSub("Bank Charge", "🏦"),
            SeedSub("Penalty", "🚨"),
            SeedSub("Application Fee", "📝"),
            SeedSub("Settlement", "✨"),
            SeedSub("Lesson", "📘"),
            SeedSub("Service Fee", "🧾"),
          ),
        ),
        SeedCat(
          "Wellness", "💪", CategoryType.EXPENSE, NeedWantType.WANT,
          listOf(
            SeedSub("Gym", "🏋️"),
            SeedSub("Sport", "🏸"),
            SeedSub("Habit", "🎯"),
            SeedSub("Well-being", "💆"),
            SeedSub("Grooming & Salon", "💈"),
            SeedSub("Therapy & Yoga", "🧘"),
          ),
        ),
        SeedCat(
          "Groceries", "🛒", CategoryType.EXPENSE, NeedWantType.WANT,
          listOf(
            SeedSub("Ration", "🌾"),
            SeedSub("Dairy", "🥛"),
            SeedSub("Fruits / Veg / Meat", "🥦"),
            SeedSub("Snacks", "🍪"),
            SeedSub("Bakery & Bread", "🍞"),
            SeedSub("Beverages", "🧃"),
          ),
        ),
        SeedCat(
          "Shopping", "🛍️", CategoryType.EXPENSE, NeedWantType.WANT,
          listOf(
            SeedSub("Clothing", "👕"),
            SeedSub("Maintenance", "🔧"),
            SeedSub("Seasonal", "⛱️"),
            SeedSub("Electronics", "📱"),
            SeedSub("Vehicle", "🚗"),
            SeedSub("Accessories", "🎒"),
          ),
        ),
        SeedCat(
          "Education", "🎓", CategoryType.EXPENSE, NeedWantType.NEED,
          listOf(
            SeedSub("Fee", "🏫"),
            SeedSub("Course", "📚"),
            SeedSub("Training", "✏️"),
            SeedSub("Books & Notes", "📖"),
            SeedSub("Exam & Cert", "🏅"),
            SeedSub("Workshop", "💻"),
          ),
        ),
        SeedCat(
          "Insurance", "🛡️", CategoryType.EXPENSE, NeedWantType.NEED,
          listOf(
            SeedSub("Life", "👴"),
            SeedSub("Health", "⛑️"),
            SeedSub("Vehicle", "🚘"),
            SeedSub("Device", "📱"),
            SeedSub("Bank", "🏦"),
            SeedSub("Home / Travel", "🏠"),
          ),
        ),
        SeedCat(
          "Household", "🏘️", CategoryType.EXPENSE, NeedWantType.WANT,
          listOf(
            SeedSub("Kitchen", "🍳"),
            SeedSub("General", "📦"),
            SeedSub("Retail", "🏬"),
            SeedSub("Repairs", "🛠️"),
            SeedSub("Furniture", "🛋️"),
            SeedSub("Cleaning & Maid", "🧹"),
          ),
        ),
        SeedCat(
          "Withdraws", "🏧", CategoryType.EXPENSE, NeedWantType.WANT,
          listOf(
            SeedSub("Internal", "⬆️"),
            SeedSub("External", "↗️"),
            SeedSub("ATM Cash Out", "💵"),
            SeedSub("Card Cash Advance", "💳"),
            SeedSub("Foreign Forex", "💱"),
            SeedSub("Misc Outflow", "📤"),
          ),
        ),
        SeedCat(
          "Investment", "📈", CategoryType.INVESTMENT, NeedWantType.NEED,
          listOf(
            SeedSub("General", "💹"),
            SeedSub("PF", "🔒"),
            SeedSub("SIP", "🔄"),
            SeedSub("Stocks", "📊"),
            SeedSub("Crypto", "💰"),
            SeedSub("FD / Gold", "🪙"),
          ),
        ),
        SeedCat(
          "Loans", "💸", CategoryType.LOAN, NeedWantType.NEED,
          listOf(
            SeedSub("Personal Loan", "🤝"),
            SeedSub("Short Loan", "⏳"),
            SeedSub("0% Loan", "🆓"),
            SeedSub("Credit", "💳"),
            SeedSub("Splitwise", "🟠"),
            SeedSub("Family / Friend Loan", "👥"),
          ),
        ),
        SeedCat(
          "Salary", "💼", CategoryType.INCOME, NeedWantType.NEED,
          listOf(
            SeedSub("Corporate", "🏢"),
            SeedSub("Allowances", "➕"),
            SeedSub("Claim / Bonus", "🎯"),
            SeedSub("Other Income", "💵"),
            SeedSub("Freelance / Side", "💻"),
            SeedSub("Overtime / Stipend", "⏱️"),
          ),
        ),
        SeedCat(
          "Deposit", "📥", CategoryType.INCOME, NeedWantType.WANT,
          listOf(
            SeedSub("Internal Deposit", "⬇️"),
            SeedSub("External Deposit", "↘️"),
            SeedSub("Cashback / Reward", "🎁"),
            SeedSub("Gift Received", "🎉"),
            SeedSub("Rental Income", "🏠"),
            SeedSub("Asset Sale", "🏷️"),
          ),
        ),
        SeedCat(
          "Refunds", "↩️", CategoryType.INCOME, NeedWantType.WANT,
          listOf(
            SeedSub("Pay App", "📲"),
            SeedSub("E-Commerce", "🛒"),
            SeedSub("Banking", "🏦"),
            SeedSub("Refund", "♻️"),
            SeedSub("Tax Refund", "🏛️"),
            SeedSub("Security Deposit", "🔑"),
          ),
        ),
        SeedCat(
          "Interest", "💰", CategoryType.INCOME, NeedWantType.NEED,
          listOf(
            SeedSub("Investment Interest", "📈"),
            SeedSub("Bank Interest", "🏦"),
            SeedSub("FD Interest", "📜"),
            SeedSub("PPF / Bond Interest", "🛡️"),
            SeedSub("P2P Interest", "🤝"),
            SeedSub("Savings Sweep Interest", "💹"),
          ),
        ),
        SeedCat(
          "Returns", "🌱", CategoryType.INCOME, NeedWantType.NEED,
          listOf(
            SeedSub("General Return", "💵"),
            SeedSub("PF Return", "🔒"),
            SeedSub("SIP Return", "🔄"),
            SeedSub("Crypto Return", "💰"),
            SeedSub("Stock Return", "📊"),
            SeedSub("Dividends", "💎"),
          ),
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
