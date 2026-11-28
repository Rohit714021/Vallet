package com.example.data.local

import android.content.Context
import android.net.Uri
import com.example.data.security.BackupResult
import com.example.data.security.CryptoBackupManager
import com.example.data.security.RestoreResult
import com.example.domain.VaultSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.withContext

class VaultRepository(
  private val context: Context,
  private val cryptoBackupManager: CryptoBackupManager,
) {
  private val dbGeneration = MutableStateFlow(0)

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
    ) { values ->
      @Suppress("UNCHECKED_CAST")
      VaultSnapshot(
        persons = values[0] as List<PersonEntity>,
        accounts = values[1] as List<AccountEntity>,
        categories = values[2] as List<CategoryEntity>,
        subCategories = values[3] as List<SubCategoryEntity>,
        transactions = values[4] as List<TransactionEntity>,
        valuations = values[5] as List<ValuationEntity>,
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
  }

  suspend fun saveSubCategory(sub: SubCategoryEntity): Long = withContext(Dispatchers.IO) {
    if (sub.id == 0L) db().subCategoryDao().insert(sub)
    else {
      db().subCategoryDao().update(sub)
      sub.id
    }
  }

  suspend fun deleteSubCategory(id: Long) = withContext(Dispatchers.IO) {
    val database = db()
    database.valuationDao().deleteBySubCategoryId(id)
    database.subCategoryDao().deleteById(id)
  }

  suspend fun saveTransaction(tx: TransactionEntity): Long = withContext(Dispatchers.IO) {
    if (tx.id == 0L) db().transactionDao().insert(tx)
    else {
      db().transactionDao().update(tx)
      tx.id
    }
  }

  suspend fun deleteTransaction(id: Long) = withContext(Dispatchers.IO) {
    db().transactionDao().deleteById(id)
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

  suspend fun resetAllData() = withContext(Dispatchers.IO) {
    val sqlDb = db().openHelper.writableDatabase
    ObsidianDatabase.resetToDefaults(sqlDb)
    dbGeneration.value += 1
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
    }
    return result
  }

  suspend fun exportCsv(targetUri: Uri, snapshot: VaultSnapshot): BackupResult {
    return cryptoBackupManager.exportCsv(targetUri, snapshot)
  }
}
