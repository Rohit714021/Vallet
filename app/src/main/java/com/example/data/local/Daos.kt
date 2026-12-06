package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonDao {
  @Query("SELECT * FROM persons ORDER BY isSelf DESC, id ASC")
  fun observeAll(): Flow<List<PersonEntity>>

  @Query("SELECT * FROM persons ORDER BY isSelf DESC, id ASC")
  suspend fun getAllOnce(): List<PersonEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(person: PersonEntity): Long

  @Update
  suspend fun update(person: PersonEntity)

  @Query("DELETE FROM persons WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface AccountDao {
  @Query("SELECT * FROM accounts ORDER BY id ASC")
  fun observeAll(): Flow<List<AccountEntity>>

  @Query("SELECT * FROM accounts ORDER BY id ASC")
  suspend fun getAllOnce(): List<AccountEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(account: AccountEntity): Long

  @Update
  suspend fun update(account: AccountEntity)

  @Query("DELETE FROM accounts WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface CategoryDao {
  @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
  fun observeAll(): Flow<List<CategoryEntity>>

  @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
  suspend fun getAllOnce(): List<CategoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(category: CategoryEntity): Long

  @Update
  suspend fun update(category: CategoryEntity)

  @Update
  suspend fun updateAll(categories: List<CategoryEntity>)

  @Query("DELETE FROM categories WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface SubCategoryDao {
  @Query("SELECT * FROM sub_categories ORDER BY sortOrder ASC, id ASC")
  fun observeAll(): Flow<List<SubCategoryEntity>>

  @Query("SELECT * FROM sub_categories ORDER BY sortOrder ASC, id ASC")
  suspend fun getAllOnce(): List<SubCategoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(sub: SubCategoryEntity): Long

  @Update
  suspend fun update(sub: SubCategoryEntity)

  @Update
  suspend fun updateAll(subs: List<SubCategoryEntity>)

  @Query("DELETE FROM sub_categories WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM sub_categories WHERE categoryId = :categoryId")
  suspend fun deleteByCategoryId(categoryId: Long)
}

@Dao
interface TransactionDao {
  @Query("SELECT * FROM transactions ORDER BY timestamp DESC, id DESC")
  fun observeAll(): Flow<List<TransactionEntity>>

  @Query("SELECT * FROM transactions ORDER BY timestamp DESC, id DESC")
  suspend fun getAllOnce(): List<TransactionEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(tx: TransactionEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(txns: List<TransactionEntity>): List<Long>

  @Update
  suspend fun update(tx: TransactionEntity)

  @Update
  suspend fun updateAll(txns: List<TransactionEntity>)

  @Query("DELETE FROM transactions WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM transactions")
  suspend fun deleteAll()
}

@Dao
interface ValuationDao {
  @Query("SELECT * FROM valuations ORDER BY timestamp ASC, id ASC")
  fun observeAll(): Flow<List<ValuationEntity>>

  @Query("SELECT * FROM valuations ORDER BY timestamp ASC, id ASC")
  suspend fun getAllOnce(): List<ValuationEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(valuation: ValuationEntity): Long

  @Query("DELETE FROM valuations WHERE subCategoryId = :subCategoryId")
  suspend fun deleteBySubCategoryId(subCategoryId: Long)

  @Query("DELETE FROM valuations")
  suspend fun deleteAll()
}

@Dao
interface RecurringRuleDao {
  @Query("SELECT * FROM recurring_rules ORDER BY isActive DESC, nextDueTimestamp ASC, id ASC")
  fun observeAll(): Flow<List<RecurringRuleEntity>>

  @Query("SELECT * FROM recurring_rules ORDER BY isActive DESC, nextDueTimestamp ASC, id ASC")
  suspend fun getAllOnce(): List<RecurringRuleEntity>

  @Query("SELECT * FROM recurring_rules WHERE isActive = 1 AND nextDueTimestamp <= :nowMillis ORDER BY nextDueTimestamp ASC, id ASC")
  suspend fun getDueActiveRules(nowMillis: Long): List<RecurringRuleEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(rule: RecurringRuleEntity): Long

  @Update
  suspend fun update(rule: RecurringRuleEntity)

  @Update
  suspend fun updateAll(rules: List<RecurringRuleEntity>)

  @Query("DELETE FROM recurring_rules WHERE id = :id")
  suspend fun deleteById(id: Long)
}
