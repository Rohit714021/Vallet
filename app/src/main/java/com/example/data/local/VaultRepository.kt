package com.example.data.local

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.data.prefs.VaultPreferences
import com.example.data.prefs.VaultSettingsState
import com.example.data.security.BackupResult
import com.example.data.security.CryptoBackupManager
import com.example.data.security.CsvImportPreviewResult
import com.example.data.security.RestoreResult
import com.example.data.security.SetupConfigReadResult
import com.example.domain.BudgetAlertMonitor
import com.example.domain.CsvImportPreview
import com.example.domain.CsvLedgerCodec
import com.example.domain.LedgerEngine
import com.example.domain.NotificationHelper
import com.example.domain.RecurringScheduler
import com.example.domain.SetupConfigBackup
import com.example.domain.VaultSnapshot
import com.example.widget.BudgetWidgetProvider
import kotlinx.coroutines.flow.first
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
    val id = if (category.id == 0L) db().categoryDao().insert(category)
    else {
      db().categoryDao().update(category)
      category.id
    }
    BudgetAlertMonitor.checkAndNotify(context)
    BudgetWidgetProvider.requestRefresh(context)
    id
  }

  suspend fun updateCategoriesOrder(categories: List<CategoryEntity>) = withContext(Dispatchers.IO) {
    db().categoryDao().updateAll(categories)
  }

  suspend fun updateSubCategoriesOrder(subs: List<SubCategoryEntity>) = withContext(Dispatchers.IO) {
    db().subCategoryDao().updateAll(subs)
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
      val result = database.withTransaction {
        val scheduled = RecurringScheduler.triggerNow(rule, nowMillis)
        scheduled.transactions.forEach { database.transactionDao().insert(it) }
        database.recurringRuleDao().update(scheduled.updatedRule)
        scheduled
      }
      if (rule.isReminderOnly) {
        val currency = runCatching { VaultPreferences(context).settingsFlow.first().currency }.getOrDefault(VaultCurrency.INR)
        NotificationHelper(context).postRecurringReminder(
          title = "⏰ Reminder: ${rule.title}",
          message = "Log ${CurrencyFormatter.formatPaise(rule.amountPaise, currency)} (${rule.frequency.label})${if (rule.note.isNotBlank()) " · ${rule.note}" else ""}",
          notificationId = ((rule.id.toInt() and 0x07FFFFFF) + 30_000),
        )
      }
      if (result.transactions.isNotEmpty()) {
        BudgetAlertMonitor.checkAndNotify(context)
        BudgetWidgetProvider.requestRefresh(context)
      }
      result.dueTimestamps.size
    }
  }

  suspend fun processDueRecurringRules(
    nowMillis: Long = System.currentTimeMillis(),
  ): Int = recurringMutex.withLock {
    withContext(Dispatchers.IO) {
      val database = db()
      val remindersToPost = mutableListOf<RecurringRuleEntity>()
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
          if (result.updatedRule != rule) {
            database.recurringRuleDao().update(result.updatedRule)
          }
          if (rule.isReminderOnly && result.dueTimestamps.isNotEmpty()) {
            remindersToPost.add(rule)
          } else if (result.transactions.isNotEmpty()) {
            result.transactions.forEach { database.transactionDao().insert(it) }
            insertedCount += result.transactions.size
          }
        }
        insertedCount
      }
      if (remindersToPost.isNotEmpty()) {
        val currency = runCatching { VaultPreferences(context).settingsFlow.first().currency }.getOrDefault(VaultCurrency.INR)
        val helper = NotificationHelper(context)
        remindersToPost.forEach { r ->
          helper.postRecurringReminder(
            title = "⏰ Reminder: ${r.title}",
            message = "Due to log ${CurrencyFormatter.formatPaise(r.amountPaise, currency)} (${r.frequency.label})${if (r.note.isNotBlank()) " · ${r.note}" else ""}",
            notificationId = ((r.id.toInt() and 0x07FFFFFF) + 30_000),
          )
        }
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

  suspend fun eraseEntriesOnly() = withContext(Dispatchers.IO) {
    val database = db()
    database.withTransaction {
      database.valuationDao().deleteAll()
      database.transactionDao().deleteAll()
    }
    BudgetWidgetProvider.requestRefresh(context)
  }

  suspend fun clearBudgetAllocations() = withContext(Dispatchers.IO) {
    val database = db()
    database.withTransaction {
      val cats = database.categoryDao().getAllOnce().filter {
        it.type == CategoryType.EXPENSE || it.type == CategoryType.INVESTMENT || it.type == CategoryType.LOAN
      }
      val catIds = cats.map { it.id }.toSet()
      val updatedCats = cats.map {
        it.copy(monthlyBudgetPaise = 0L, allocationUsesPercent = false, budgetPercent = 0.0)
      }
      val updatedSubs = database.subCategoryDao().getAllOnce()
        .filter { it.categoryId in catIds && it.monthlyBudgetPaise != 0L }
        .map { it.copy(monthlyBudgetPaise = 0L) }
      if (updatedCats.isNotEmpty()) database.categoryDao().updateAll(updatedCats)
      if (updatedSubs.isNotEmpty()) database.subCategoryDao().updateAll(updatedSubs)
    }
    BudgetAlertMonitor.checkAndNotify(context)
    BudgetWidgetProvider.requestRefresh(context)
  }

  suspend fun clearExpectedIncomes() = withContext(Dispatchers.IO) {
    val database = db()
    database.withTransaction {
      val cats = database.categoryDao().getAllOnce().filter { it.type == CategoryType.INCOME }
      val catIds = cats.map { it.id }.toSet()
      val updatedCats = cats.map {
        it.copy(monthlyBudgetPaise = 0L, allocationUsesPercent = false, budgetPercent = 0.0)
      }
      val updatedSubs = database.subCategoryDao().getAllOnce()
        .filter { it.categoryId in catIds && it.monthlyBudgetPaise != 0L }
        .map { it.copy(monthlyBudgetPaise = 0L) }
      if (updatedCats.isNotEmpty()) database.categoryDao().updateAll(updatedCats)
      if (updatedSubs.isNotEmpty()) database.subCategoryDao().updateAll(updatedSubs)
    }
  }

  suspend fun bulkInsertEntries(transactions: List<TransactionEntity>): Int = withContext(Dispatchers.IO) {
    if (transactions.isEmpty()) return@withContext 0
    val clean = transactions.map { it.copy(id = 0L, recurringRuleId = null) }
    val database = db()
    database.withTransaction {
      database.transactionDao().insertAll(clean)
    }
    BudgetAlertMonitor.checkAndNotify(context)
    BudgetWidgetProvider.requestRefresh(context)
    clean.size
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

  suspend fun exportCsv(
    targetUri: Uri,
    snapshot: VaultSnapshot,
    fromMillis: Long? = null,
    toMillis: Long? = null,
  ): BackupResult {
    return cryptoBackupManager.exportCsv(targetUri, snapshot, fromMillis, toMillis)
  }

  suspend fun exportSetupConfig(
    targetUri: Uri,
    snapshot: VaultSnapshot,
    settings: VaultSettingsState,
  ): BackupResult {
    return cryptoBackupManager.exportSetupConfig(targetUri, snapshot, settings)
  }

  suspend fun importSetupConfig(sourceUri: Uri): SetupConfigReadResult = withContext(Dispatchers.IO) {
    when (val read = cryptoBackupManager.readSetupConfig(sourceUri)) {
      is SetupConfigReadResult.Failure -> read
      is SetupConfigReadResult.Ready -> {
        applySetupConfigBackup(read.backup)
        read
      }
    }
  }

  private suspend fun applySetupConfigBackup(backup: SetupConfigBackup) {
    val database = db()
    database.withTransaction {
      val existingPersons = database.personDao().getAllOnce().toMutableList()
      val existingAccounts = database.accountDao().getAllOnce().toMutableList()
      val existingCats = database.categoryDao().getAllOnce().toMutableList()
      val existingSubs = database.subCategoryDao().getAllOnce().toMutableList()
      val existingRules = database.recurringRuleDao().getAllOnce().toMutableList()

      val personByKey = existingPersons.associateBy { CsvLedgerCodec.normalizeKey(it.name) }.toMutableMap()
      val oldPersonToNewId = mutableMapOf<Long, Long>()
      val selfPerson = existingPersons.firstOrNull { it.isSelf }

      backup.persons.forEach { dto ->
        val matched = if (dto.isSelf) selfPerson else personByKey[CsvLedgerCodec.normalizeKey(dto.name)]
        if (matched != null) {
          val updated = matched.copy(
            name = dto.name.trim(),
            icon = dto.icon.ifBlank { matched.icon },
            openingDuePaise = if (matched.isSelf) 0L else dto.openingDuePaise,
          )
          database.personDao().update(updated)
          oldPersonToNewId[dto.id] = updated.id
        } else {
          val entity = PersonEntity(
            name = dto.name.trim(),
            icon = dto.icon.ifBlank { "👤" },
            isSelf = dto.isSelf && selfPerson == null,
            openingDuePaise = if (dto.isSelf) 0L else dto.openingDuePaise,
          )
          val newId = database.personDao().insert(entity)
          val saved = entity.copy(id = newId)
          existingPersons.add(saved)
          personByKey[CsvLedgerCodec.normalizeKey(saved.name)] = saved
          oldPersonToNewId[dto.id] = newId
        }
      }
      val fallbackMeId = existingPersons.firstOrNull { it.isSelf }?.id ?: existingPersons.firstOrNull()?.id ?: 1L

      val accByKey = existingAccounts.associateBy { CsvLedgerCodec.normalizeKey(it.name) }.toMutableMap()
      val oldAccToNewId = mutableMapOf<Long, Long>()
      backup.accounts.forEach { dto ->
        val ownerId = oldPersonToNewId[dto.ownerPersonId] ?: fallbackMeId
        val matched = accByKey[CsvLedgerCodec.normalizeKey(dto.name)]
        if (matched != null) {
          val updated = matched.copy(
            name = dto.name.trim(),
            icon = dto.icon.ifBlank { matched.icon },
            kind = dto.kind,
            ownerPersonId = ownerId,
            openingBalancePaise = dto.openingBalancePaise,
            archived = dto.archived,
          )
          database.accountDao().update(updated)
          oldAccToNewId[dto.id] = updated.id
        } else {
          val entity = AccountEntity(
            name = dto.name.trim(),
            icon = dto.icon.ifBlank { "🏦" },
            kind = dto.kind,
            ownerPersonId = ownerId,
            openingBalancePaise = dto.openingBalancePaise,
            archived = dto.archived,
          )
          val newId = database.accountDao().insert(entity)
          val saved = entity.copy(id = newId)
          existingAccounts.add(saved)
          accByKey[CsvLedgerCodec.normalizeKey(saved.name)] = saved
          oldAccToNewId[dto.id] = newId
        }
      }

      val catByKey = existingCats.associateBy { "${CsvLedgerCodec.normalizeKey(it.name)}|${it.type.name}" }.toMutableMap()
      val oldCatToNewId = mutableMapOf<Long, Long>()
      backup.categories.forEach { dto ->
        val key = "${CsvLedgerCodec.normalizeKey(dto.name)}|${dto.type.name}"
        val matched = catByKey[key]
        if (matched != null) {
          val updated = matched.copy(
            name = dto.name.trim(),
            icon = dto.icon.ifBlank { matched.icon },
            sortOrder = dto.sortOrder,
            monthlyBudgetPaise = dto.monthlyBudgetPaise,
            allocationUsesPercent = dto.allocationUsesPercent,
            budgetPercent = dto.budgetPercent,
          )
          database.categoryDao().update(updated)
          oldCatToNewId[dto.id] = updated.id
        } else {
          val entity = CategoryEntity(
            name = dto.name.trim(),
            icon = dto.icon.ifBlank { "📁" },
            type = dto.type,
            sortOrder = dto.sortOrder,
            monthlyBudgetPaise = dto.monthlyBudgetPaise,
            allocationUsesPercent = dto.allocationUsesPercent,
            budgetPercent = dto.budgetPercent,
          )
          val newId = database.categoryDao().insert(entity)
          val saved = entity.copy(id = newId)
          existingCats.add(saved)
          catByKey[key] = saved
          oldCatToNewId[dto.id] = newId
        }
      }

      val subByKey = existingSubs.associateBy { "${it.categoryId}|${CsvLedgerCodec.normalizeKey(it.name)}" }.toMutableMap()
      val oldSubToNewId = mutableMapOf<Long, Long>()
      backup.subCategories.forEach { dto ->
        val mappedCatId = oldCatToNewId[dto.categoryId] ?: return@forEach
        val key = "$mappedCatId|${CsvLedgerCodec.normalizeKey(dto.name)}"
        val matched = subByKey[key]
        if (matched != null) {
          val updated = matched.copy(
            name = dto.name.trim(),
            icon = dto.icon.ifBlank { matched.icon },
            monthlyBudgetPaise = dto.monthlyBudgetPaise,
            needWant = dto.needWant,
            paysLoan = dto.paysLoan,
            openingInvestedPaise = dto.openingInvestedPaise,
            sortOrder = dto.sortOrder,
          )
          database.subCategoryDao().update(updated)
          oldSubToNewId[dto.id] = updated.id
        } else {
          val entity = SubCategoryEntity(
            categoryId = mappedCatId,
            name = dto.name.trim(),
            icon = dto.icon.ifBlank { "•" },
            monthlyBudgetPaise = dto.monthlyBudgetPaise,
            needWant = dto.needWant,
            paysLoan = dto.paysLoan,
            openingInvestedPaise = dto.openingInvestedPaise,
            sortOrder = dto.sortOrder,
          )
          val newId = database.subCategoryDao().insert(entity)
          val saved = entity.copy(id = newId)
          existingSubs.add(saved)
          subByKey[key] = saved
          oldSubToNewId[dto.id] = newId
        }
      }

      val ruleByKey = existingRules.associateBy { "${CsvLedgerCodec.normalizeKey(it.title)}|${it.subCategoryId}" }
      backup.recurringRules.forEach { dto ->
        val mappedSubId = oldSubToNewId[dto.subCategoryId] ?: return@forEach
        val mappedPersonId = oldPersonToNewId[dto.personId] ?: fallbackMeId
        val mappedFromId = dto.fromAccountId?.let { oldAccToNewId[it] }
        val mappedToId = dto.toAccountId?.let { oldAccToNewId[it] }
        val key = "${CsvLedgerCodec.normalizeKey(dto.title)}|$mappedSubId"
        val matched = ruleByKey[key]
        if (matched != null) {
          database.recurringRuleDao().update(
            matched.copy(
              amountPaise = dto.amountPaise,
              fromAccountId = mappedFromId,
              toAccountId = mappedToId,
              personId = mappedPersonId,
              important = dto.important,
              note = dto.note,
              frequency = dto.frequency,
              nextDueTimestamp = dto.nextDueTimestamp,
              isActive = dto.isActive,
              endTimestamp = dto.endTimestamp,
              isReminderOnly = dto.isReminderOnly,
            ),
          )
        } else {
          database.recurringRuleDao().insert(
            RecurringRuleEntity(
              title = dto.title,
              amountPaise = dto.amountPaise,
              subCategoryId = mappedSubId,
              fromAccountId = mappedFromId,
              toAccountId = mappedToId,
              personId = mappedPersonId,
              important = dto.important,
              note = dto.note,
              frequency = dto.frequency,
              nextDueTimestamp = dto.nextDueTimestamp,
              isActive = dto.isActive,
              endTimestamp = dto.endTimestamp,
              isReminderOnly = dto.isReminderOnly,
            ),
          )
        }
      }
    }
    BudgetAlertMonitor.checkAndNotify(context)
    BudgetWidgetProvider.requestRefresh(context)
  }

  suspend fun exportSampleCsv(targetUri: Uri, snapshot: VaultSnapshot): BackupResult {
    return cryptoBackupManager.exportSampleCsv(targetUri, snapshot)
  }

  suspend fun previewCsvImport(sourceUri: Uri, snapshot: VaultSnapshot): CsvImportPreviewResult {
    return cryptoBackupManager.readCsvPreview(sourceUri, snapshot)
  }

  suspend fun commitCsvImport(
    preview: CsvImportPreview,
    skipDuplicates: Boolean,
    replaceExisting: Boolean = false,
  ): Int =
    withContext(Dispatchers.IO) {
      val rowsToImport = if (replaceExisting || !skipDuplicates) {
        preview.parsedEntries
      } else {
        preview.parsedEntries.filter { !it.isDuplicate }
      }
      if (rowsToImport.isEmpty() && !replaceExisting) return@withContext 0

      val database = db()
      val insertedCount = database.withTransaction {
        if (replaceExisting) {
          database.transactionDao().deleteAll()
        }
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
