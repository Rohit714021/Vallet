package com.example.data.local

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.security.BackupResult
import com.example.data.security.CryptoBackupManager
import com.example.data.security.CsvImportPreviewResult
import com.example.data.security.RestoreResult
import com.example.domain.BudgetAlertMonitor
import com.example.domain.CsvImportPreview
import com.example.domain.CsvLedgerCodec
import com.example.domain.LedgerEngine
import com.example.domain.RecurringScheduler
import com.example.domain.VaultSnapshot
import com.example.widget.BudgetWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class VaultRepository(
  private val context: Context,
  private val cryptoBackupManager: CryptoBackupManager,
) {
  private val dbGeneration = MutableStateFlow(0)
  private val recurringMutex = Mutex()

  private fun db(): ObsidianDatabase = ObsidianDatabase.getInstance(context)

  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  val snapshotFlow: Flow<VaultSnapshot> = dbGeneration.flatMapLatest {
    val database = db()
    combine(
      database.personDao().observeAll(),
      database.accountDao().observeAll(),
      database.categoryDao().observeAll(),
      database.subCategoryDao().observeAll(),
      database.transactionDao().observeAll(),
      database.valuationDao().observeAll(),
      database.recurringRuleDao().observeAll(),
    ) { values ->
      @Suppress("UNCHECKED_CAST")
      VaultSnapshot(
        persons = values[0] as List<PersonEntity>,
        accounts = values[1] as List<AccountEntity>,
        categories = values[2] as List<CategoryEntity>,
        subCategories = values[3] as List<SubCategoryEntity>,
        transactions = values[4] as List<TransactionEntity>,
        valuations = values[5] as List<ValuationEntity>,
        recurringRules = values[6] as List<RecurringRuleEntity>,
      )
    }
  }

  suspend fun savePerson(person: PersonEntity): Long = withContext(Dispatchers.IO) {
    if (person.id == 0L) db().personDao().insert(person)
    else {
      db().personDao().update(person)
      person.id
    }
  }

  suspend fun deletePerson(id: Long) = withContext(Dispatchers.IO) {
    db().personDao().deleteById(id)
  }

  suspend fun saveAccount(account: AccountEntity): Long = withContext(Dispatchers.IO) {
    if (account.id == 0L) db().accountDao().insert(account)
    else {
      db().accountDao().update(account)
      account.id
    }
  }

  suspend fun deleteAccount(id: Long) = withContext(Dispatchers.IO) {
    db().accountDao().deleteById(id)
  }

  suspend fun saveCategory(category: CategoryEntity): Long = withContext(Dispatchers.IO) {
    if (category.id == 0L) db().categoryDao().insert(category)
    else {
      db().categoryDao().update(category)
      category.id
    }
  }

  suspend fun deleteCategory(id: Long) = withContext(Dispatchers.IO) {
    val database = db()
    val subs = database.subCategoryDao().getAllOnce().filter { it.categoryId == id }
    subs.forEach { database.valuationDao().deleteBySubCategoryId(it.id) }
    database.subCategoryDao().deleteByCategoryId(id)
    database.categoryDao().deleteById(id)
    BudgetWidgetProvider.requestRefresh(context)
  }

  suspend fun saveSubCategory(sub: SubCategoryEntity): Long = withContext(Dispatchers.IO) {
    val id = if (sub.id == 0L) db().subCategoryDao().insert(sub)
    else {
      db().subCategoryDao().update(sub)
      sub.id
    }
    BudgetAlertMonitor.checkAndNotify(context)
    BudgetWidgetProvider.requestRefresh(context)
    id
  }

  suspend fun deleteSubCategory(id: Long) = withContext(Dispatchers.IO) {
    val database = db()
    database.valuationDao().deleteBySubCategoryId(id)
    database.subCategoryDao().deleteById(id)
    BudgetWidgetProvider.requestRefresh(context)
  }

  suspend fun saveTransaction(tx: TransactionEntity): Long = withContext(Dispatchers.IO) {
    val id = if (tx.id == 0L) db().transactionDao().insert(tx)
    else {
      db().transactionDao().update(tx)
      tx.id
    }
    BudgetAlertMonitor.checkAndNotify(context)
    BudgetWidgetProvider.requestRefresh(context)
    id
  }

  suspend fun deleteTransaction(id: Long) = withContext(Dispatchers.IO) {
    db().transactionDao().deleteById(id)
    BudgetAlertMonitor.checkAndNotify(context)
    BudgetWidgetProvider.requestRefresh(context)
  }

  suspend fun saveValuation(subCategoryId: Long, valuePaise: Long, timestamp: Long = System.currentTimeMillis()): Long =
    withContext(Dispatchers.IO) {
      db().valuationDao().insert(
        ValuationEntity(
          subCategoryId = subCategoryId,
          valuePaise = valuePaise,
          timestamp = timestamp,
        )
      )
    }

  suspend fun saveRecurringRule(rule: RecurringRuleEntity): Long = withContext(Dispatchers.IO) {
    if (rule.id == 0L) db().recurringRuleDao().insert(rule)
    else {
      db().recurringRuleDao().update(rule)
      rule.id
    }
  }

  suspend fun deleteRecurringRule(id: Long) = withContext(Dispatchers.IO) {
    db().recurringRuleDao().deleteById(id)
  }

  suspend fun runRecurringRuleNow(
    rule: RecurringRuleEntity,
    nowMillis: Long = System.currentTimeMillis(),
  ): Int = recurringMutex.withLock {
    withContext(Dispatchers.IO) {
      val database = db()
      val count = database.withTransaction {
        val result = RecurringScheduler.triggerNow(rule, nowMillis)
        result.transactions.forEach { database.transactionDao().insert(it) }
        database.recurringRuleDao().update(result.updatedRule)
        result.transactions.size
      }
      if (count > 0) {
        BudgetAlertMonitor.checkAndNotify(context)
        BudgetWidgetProvider.requestRefresh(context)
      }
      count
    }
  }

  suspend fun processDueRecurringRules(
    nowMillis: Long = System.currentTimeMillis(),
  ): Int = recurringMutex.withLock {
    withContext(Dispatchers.IO) {
      val database = db()
      val inserted = database.withTransaction {
        val dueRules = database.recurringRuleDao().getDueActiveRules(nowMillis)
        if (dueRules.isEmpty()) return@withTransaction 0

        val validSubIds = database.subCategoryDao().getAllOnce().map { it.id }.toSet()
        val validAccountIds = database.accountDao().getAllOnce().map { it.id }.toSet()
        val validPersonIds = database.personDao().getAllOnce().map { it.id }.toSet()

        var insertedCount = 0
        for (rule in dueRules) {
          val subValid = rule.subCategoryId in validSubIds
          val personValid = rule.personId in validPersonIds
          val fromValid = rule.fromAccountId == null || rule.fromAccountId in validAccountIds
          val toValid = rule.toAccountId == null || rule.toAccountId in validAccountIds
          if (!subValid || !personValid || !fromValid || !toValid) {
            database.recurringRuleDao().update(rule.copy(isActive = false))
            continue
          }

          val result = RecurringScheduler.materializeDue(rule, nowMillis)
          if (result.transactions.isNotEmpty()) {
            result.transactions.forEach { database.transactionDao().insert(it) }
            database.recurringRuleDao().update(result.updatedRule)
            insertedCount += result.transactions.size
          }
        }
        insertedCount
      }
      if (inserted > 0) {
        BudgetAlertMonitor.checkAndNotify(context)
        BudgetWidgetProvider.requestRefresh(context)
      }
      inserted
    }
  }

  suspend fun resetAllData() = withContext(Dispatchers.IO) {
    val sqlDb = db().openHelper.writableDatabase
    ObsidianDatabase.resetToDefaults(sqlDb)
    dbGeneration.value += 1
    BudgetWidgetProvider.requestRefresh(context)
  }

  suspend fun exportEncryptedBackup(targetUri: Uri, passphrase: String): BackupResult {
    return cryptoBackupManager.exportEncryptedDatabase(targetUri, passphrase, db())
  }

  suspend fun restoreEncryptedBackup(sourceUri: Uri, passphrase: String): RestoreResult {
    val result = cryptoBackupManager.restoreEncryptedDatabase(sourceUri, passphrase) {
      ObsidianDatabase.closeAndClearInstance()
    }
    if (result is RestoreResult.Success) {
      db()
      dbGeneration.value += 1
      BudgetWidgetProvider.requestRefresh(context)
    }
    return result
  }

  suspend fun exportCsv(targetUri: Uri, snapshot: VaultSnapshot): BackupResult {
    return cryptoBackupManager.exportCsv(targetUri, snapshot)
  }

  suspend fun exportSampleCsv(targetUri: Uri, snapshot: VaultSnapshot): BackupResult {
    return cryptoBackupManager.exportSampleCsv(targetUri, snapshot)
  }

  suspend fun previewCsvImport(sourceUri: Uri, snapshot: VaultSnapshot): CsvImportPreviewResult {
    return cryptoBackupManager.readCsvPreview(sourceUri, snapshot)
  }

  suspend fun commitCsvImport(preview: CsvImportPreview, skipDuplicates: Boolean): Int =
    withContext(Dispatchers.IO) {
      val rowsToImport = if (skipDuplicates) {
        preview.parsedEntries.filter { !it.isDuplicate }
      } else {
        preview.parsedEntries
      }
      if (rowsToImport.isEmpty()) return@withContext 0

      val database = db()
      val insertedCount = database.withTransaction {
        val persons = database.personDao().getAllOnce().toMutableList()
        val accounts = database.accountDao().getAllOnce().toMutableList()
        val categories = database.categoryDao().getAllOnce().toMutableList()
        val subCategories = database.subCategoryDao().getAllOnce().toMutableList()

        val meId = persons.firstOrNull { it.isSelf }?.id ?: persons.firstOrNull()?.id ?: run {
          val id = database.personDao().insert(PersonEntity(name = "Me", icon = "🙂", isSelf = true))
          persons.add(PersonEntity(id = id, name = "Me", icon = "🙂", isSelf = true))
          id
        }

        val personByKey = persons.associateBy { CsvLedgerCodec.normalizeKey(it.name) }.toMutableMap()
        val accountByKey = accounts.associateBy { CsvLedgerCodec.normalizeKey(it.name) }.toMutableMap()
        val catByKey = categories.associateBy { "${CsvLedgerCodec.normalizeKey(it.name)}|${it.type.name}" }.toMutableMap()
        val subByKey = subCategories.associateBy {
          "${it.categoryId}|${CsvLedgerCodec.normalizeKey(it.name)}"
        }.toMutableMap()

        suspend fun ensurePerson(name: String): Long {
          val key = CsvLedgerCodec.normalizeKey(name)
          personByKey[key]?.let { return it.id }
          val entity = PersonEntity(name = name.trim(), icon = "👤", isSelf = false)
          val id = database.personDao().insert(entity)
          val saved = entity.copy(id = id)
          persons.add(saved)
          personByKey[key] = saved
          return id
        }

        suspend fun ensureAccount(name: String): Long {
          val key = CsvLedgerCodec.normalizeKey(name)
          accountByKey[key]?.let { return it.id }
          val kind = if (name.contains("cash", ignoreCase = true)) AccountKind.CASH else AccountKind.BANK
          val icon = if (kind == AccountKind.CASH) "💵" else "🏦"
          val entity = AccountEntity(
            name = name.trim(),
            icon = icon,
            kind = kind,
            ownerPersonId = meId,
            openingBalancePaise = 0L,
          )
          val id = database.accountDao().insert(entity)
          val saved = entity.copy(id = id)
          accounts.add(saved)
          accountByKey[key] = saved
          return id
        }

        suspend fun ensureCategory(name: String, type: CategoryType): Long {
          val key = "${CsvLedgerCodec.normalizeKey(name)}|${type.name}"
          catByKey[key]?.let { return it.id }
          val icon = when (type) {
            CategoryType.EXPENSE -> "📁"
            CategoryType.INCOME -> "💼"
            CategoryType.INVESTMENT -> "📈"
            CategoryType.LOAN -> "💸"
            CategoryType.TRANSFER -> "🔁"
          }
          val entity = CategoryEntity(
            name = name.trim(),
            icon = icon,
            type = type,
            sortOrder = categories.size,
          )
          val id = database.categoryDao().insert(entity)
          val saved = entity.copy(id = id)
          categories.add(saved)
          catByKey[key] = saved
          return id
        }

        suspend fun ensureSubCategory(categoryId: Long, name: String, type: CategoryType): Long {
          val key = "$categoryId|${CsvLedgerCodec.normalizeKey(name)}"
          subByKey[key]?.let { return it.id }
          val siblingCount = subCategories.count { it.categoryId == categoryId }
          val entity = SubCategoryEntity(
            categoryId = categoryId,
            name = name.trim(),
            icon = "•",
            needWant = if (type == CategoryType.EXPENSE) NeedWantType.NEED else NeedWantType.NEED,
            sortOrder = siblingCount,
          )
          val id = database.subCategoryDao().insert(entity)
          val saved = entity.copy(id = id)
          subCategories.add(saved)
          subByKey[key] = saved
          return id
        }

        var count = 0
        for (entry in rowsToImport) {
          val personId = ensurePerson(entry.personName)
          val fromId = entry.fromAccountName?.let { ensureAccount(it) }
          val toId = entry.toAccountName?.let { ensureAccount(it) }
          val catId = ensureCategory(entry.categoryName, entry.categoryType)
          val subId = ensureSubCategory(catId, entry.subCategoryName, entry.categoryType)
          val loanPersonId = entry.loanWithName?.let { ensurePerson(it) }
          val splitJson = if (entry.splitShares.size >= 2) {
            val shares = entry.splitShares.map { s ->
              SplitShare(personId = ensurePerson(s.personName), amountPaise = s.amountPaise)
            }
            SplitCodec.encode(shares)
          } else null

          val tx = TransactionEntity(
            timestamp = entry.timestampMillis,
            amountPaise = entry.amountPaise,
            subCategoryId = subId,
            fromAccountId = fromId,
            toAccountId = toId,
            personId = personId,
            important = entry.important,
            note = entry.note,
            loanDirection = entry.loanDirection,
            loanPersonId = loanPersonId,
            splitJson = splitJson,
          )

          val workingSnapshot = VaultSnapshot(
            persons = persons,
            accounts = accounts,
            categories = categories,
            subCategories = subCategories,
          )
          if (LedgerEngine.validate(workingSnapshot, tx) == null) {
            database.transactionDao().insert(tx)
            count++
          }
        }
        count
      }

      if (insertedCount > 0) {
        BudgetAlertMonitor.checkAndNotify(context)
        BudgetWidgetProvider.requestRefresh(context)
      }
      insertedCount
    }
}
