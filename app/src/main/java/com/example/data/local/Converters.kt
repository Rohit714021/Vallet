package com.example.data.local

import androidx.room.TypeConverter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class VaultConverters {
  @TypeConverter
  fun fromAccountKind(value: AccountKind): String = value.name

  @TypeConverter
  fun toAccountKind(value: String): AccountKind =
    runCatching { AccountKind.valueOf(value) }.getOrDefault(AccountKind.BANK)

  @TypeConverter
  fun fromCategoryType(value: CategoryType): String = value.name

  @TypeConverter
  fun toCategoryType(value: String): CategoryType =
    runCatching { CategoryType.valueOf(value) }.getOrDefault(CategoryType.EXPENSE)

  @TypeConverter
  fun fromNeedWantType(value: NeedWantType): String = value.name

  @TypeConverter
  fun toNeedWantType(value: String): NeedWantType =
    runCatching { NeedWantType.valueOf(value) }.getOrDefault(NeedWantType.NEED)

  @TypeConverter
  fun fromLoanDirection(value: LoanDirection?): String? = value?.name

  @TypeConverter
  fun toLoanDirection(value: String?): LoanDirection? =
    value?.let { runCatching { LoanDirection.valueOf(it) }.getOrNull() }

  @TypeConverter
  fun fromRecurrenceFrequency(value: RecurrenceFrequency): String = value.name

  @TypeConverter
  fun toRecurrenceFrequency(value: String): RecurrenceFrequency =
    runCatching { RecurrenceFrequency.valueOf(value) }.getOrDefault(RecurrenceFrequency.MONTHLY)
}

object SplitCodec {
  private val json = Json { ignoreUnknownKeys = true }

  fun encode(shares: List<SplitShare>?): String? {
    if (shares.isNullOrEmpty()) return null
    return json.encodeToString(shares)
  }

  fun decode(raw: String?): List<SplitShare> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching { json.decodeFromString<List<SplitShare>>(raw) }.getOrDefault(emptyList())
  }
}
