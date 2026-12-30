package com.example.data.local

import androidx.room.TypeConverter
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encodeToString
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

fun parseAccountKind(value: String): AccountKind = when (value.trim().uppercase()) {
  "CASH" -> AccountKind.WALLET
  "CRYPTO" -> AccountKind.DEMAT
  "INVESTMENT" -> AccountKind.EQUITIES
  else -> runCatching { AccountKind.valueOf(value.trim().uppercase()) }.getOrDefault(AccountKind.BANK)
}

object AccountKindSerializer : KSerializer<AccountKind> {
  override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("AccountKind", PrimitiveKind.STRING)
  override fun serialize(encoder: Encoder, value: AccountKind) = encoder.encodeString(value.name)
  override fun deserialize(decoder: Decoder): AccountKind = parseAccountKind(decoder.decodeString())
}

class VaultConverters {
  @TypeConverter
  fun fromAccountKind(value: AccountKind): String = value.name

  @TypeConverter
  fun toAccountKind(value: String): AccountKind = parseAccountKind(value)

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

  @TypeConverter
  fun fromInvestmentSectorType(value: InvestmentSectorType): String = value.name

  @TypeConverter
  fun toInvestmentSectorType(value: String): InvestmentSectorType =
    runCatching { InvestmentSectorType.valueOf(value) }.getOrDefault(InvestmentSectorType.EQUITIES)

  @TypeConverter
  fun fromLoanType(value: LoanType): String = value.name

  @TypeConverter
  fun toLoanType(value: String): LoanType =
    runCatching { LoanType.valueOf(value) }.getOrDefault(LoanType.PERSONAL_LOAN)

  @TypeConverter
  fun fromInsuranceType(value: InsuranceType): String = value.name

  @TypeConverter
  fun toInsuranceType(value: String): InsuranceType =
    runCatching { InsuranceType.valueOf(value) }.getOrDefault(InsuranceType.HEALTH)

  @TypeConverter
  fun fromPremiumFrequency(value: PremiumFrequency): String = value.name

  @TypeConverter
  fun toPremiumFrequency(value: String): PremiumFrequency =
    runCatching { PremiumFrequency.valueOf(value) }.getOrDefault(PremiumFrequency.ANNUALLY)

  @TypeConverter
  fun fromTransactionNature(value: TransactionNature?): String? = value?.name

  @TypeConverter
  fun toTransactionNature(value: String?): TransactionNature? =
    value?.let { runCatching { TransactionNature.valueOf(it) }.getOrNull() }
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
