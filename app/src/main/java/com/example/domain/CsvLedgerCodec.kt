package com.example.domain

import com.example.data.local.AccountEntity
import com.example.data.local.AccountKind
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryType
import com.example.data.local.InsuranceType
import com.example.data.local.InvestmentSectorType
import com.example.data.local.LoanDirection
import com.example.data.local.LoanType
import com.example.data.local.NeedWantType
import com.example.data.local.PersonEntity
import com.example.data.local.PremiumFrequency
import com.example.data.local.RecurrenceFrequency
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.SplitCodec
import com.example.data.local.SplitShare
import com.example.data.local.SubCategoryEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.isInvestmentAccount
import com.example.data.prefs.VaultSettingsState
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class ImportedSplitSpec(
  val personName: String,
  val amountPaise: Long,
)

data class ImportedCsvEntry(
  val rowNumber: Int,
  val timestampMillis: Long,
  val amountPaise: Long,
  val categoryType: CategoryType,
  val categoryName: String,
  val subCategoryName: String,
  val fromAccountName: String?,
  val toAccountName: String?,
  val personName: String,
  val important: Boolean,
  val note: String,
  val splitShares: List<ImportedSplitSpec>,
  val loanWithName: String?,
  val loanDirection: LoanDirection?,
  val isDuplicate: Boolean,
)

data class CsvImportPreview(
  val fileName: String,
  val totalDataRows: Int,
  val parsedEntries: List<ImportedCsvEntry>,
  val rowErrors: List<String>,
  val newPeopleNames: List<String>,
  val newAccountNames: List<String>,
  val newCategorySpecs: List<Pair<String, CategoryType>>,
  val newSubCategoryLabels: List<String>,
) {
  val newCount: Int get() = parsedEntries.count { !it.isDuplicate }
  val duplicateCount: Int get() = parsedEntries.count { it.isDuplicate }
  val totalValidCount: Int get() = parsedEntries.size
}

object CsvLedgerCodec {

  private val CSV_HEADERS = listOf(
    "Date",
    "Amount",
    "Person",
    "From",
    "To",
    "Category",
    "Sub category",
    "Type",
    "Description",
    "Important",
    "Split",
    "Loan with",
    "Loan direction",
  )

  private val DATE_TIME_FORMATTERS: List<DateTimeFormatter> = listOf(
    DateTimeFormatter.ISO_LOCAL_DATE_TIME,
    ciPattern("yyyy-MM-dd HH:mm:ss"),
    ciPattern("yyyy-MM-dd HH:mm"),
    ciPattern("yyyy-MM-dd h:mm a"),
    ciPattern("yyyy-MM-dd hh:mm a"),
    ciPattern("dd/MM/yyyy HH:mm:ss"),
    ciPattern("dd/MM/yyyy HH:mm"),
    ciPattern("dd/MM/yyyy hh:mm a"),
    ciPattern("dd/MM/yyyy h:mm a"),
    ciPattern("d/M/yyyy HH:mm"),
    ciPattern("d/M/yyyy h:mm a"),
    ciPattern("dd-MM-yyyy HH:mm:ss"),
    ciPattern("dd-MM-yyyy HH:mm"),
    ciPattern("dd-MM-yyyy h:mm a"),
    ciPattern("dd MMM yyyy, h:mm a"),
    ciPattern("dd MMM yyyy, hh:mm a"),
    ciPattern("dd MMM yyyy HH:mm"),
    ciPattern("d MMM yyyy, h:mm a"),
    ciPattern("MM/dd/yyyy HH:mm"),
    ciPattern("MM/dd/yyyy h:mm a"),
  )

  private val DATE_ONLY_FORMATTERS: List<DateTimeFormatter> = listOf(
    DateTimeFormatter.ISO_LOCAL_DATE,
    ciPattern("dd/MM/yyyy"),
    ciPattern("d/M/yyyy"),
    ciPattern("dd-MM-yyyy"),
    ciPattern("d-M-yyyy"),
    ciPattern("dd MMM yyyy"),
    ciPattern("d MMM yyyy"),
    ciPattern("MM/dd/yyyy"),
    ciPattern("M/d/yyyy"),
  )

  private fun ciPattern(pattern: String): DateTimeFormatter =
    DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern).toFormatter(Locale.US)

  fun formatAmountForCsv(paise: Long): String {
    val absVal = abs(paise)
    val whole = absVal / 100L
    val rem = (absVal % 100L).toInt()
    val sign = if (paise < 0L) "-" else ""
    return if (rem == 0) "$sign$whole" else "$sign$whole.${rem.toString().padStart(2, '0')}"
  }

  fun buildCsv(
    snapshot: VaultSnapshot,
    fromMillis: Long? = null,
    toMillis: Long? = null,
  ): String {
    fun cell(v: String?): String {
      var s = v ?: ""
      if (s.startsWith("=") || s.startsWith("+") || s.startsWith("-") ||
        s.startsWith("@") || s.startsWith("\t") || s.startsWith("\r")
      ) {
        s = "'$s"
      }
      return "\"${s.replace("\"", "\"\"")}\""
    }

    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val filteredTxns = snapshot.transactions.filter { tx ->
      (fromMillis == null || tx.timestamp >= fromMillis) &&
        (toMillis == null || tx.timestamp <= toMillis)
    }
    val rows = filteredTxns.sortedBy { it.timestamp }.map { tx ->
      val sub = snapshot.subCategoryMap[tx.subCategoryId]
      val cat = sub?.let { snapshot.categoryMap[it.categoryId] }
      val shares = SplitCodec.decode(tx.splitJson)
      val splitStr = shares.joinToString("; ") { share ->
        val pName = snapshot.personMap[share.personId]?.name ?: "?"
        "$pName: ${formatAmountForCsv(share.amountPaise)}"
      }
      val loanDirStr = when (cat?.type) {
        CategoryType.LOAN -> tx.loanDirection?.label ?: ""
        CategoryType.INVESTMENT -> tx.loanDirection?.let {
          if (it == LoanDirection.GET) "Take out" else "Invest"
        } ?: ""
        else -> ""
      }

      listOf(
        dateFmt.format(Date(tx.timestamp)),
        formatAmountForCsv(tx.amountPaise),
        snapshot.personMap[tx.personId]?.name ?: "",
        tx.fromAccountId?.let { snapshot.accountMap[it]?.name } ?: "",
        tx.toAccountId?.let { snapshot.accountMap[it]?.name } ?: "",
        cat?.name ?: "",
        sub?.name ?: "",
        cat?.type?.label ?: "",
        tx.note,
        if (tx.important) "Yes" else "No",
        splitStr,
        tx.loanPersonId?.let { snapshot.personMap[it]?.name } ?: "",
        loanDirStr,
      )
    }
    return "\uFEFF" + (listOf(CSV_HEADERS) + rows).joinToString("\r\n") { row ->
      row.joinToString(",") { cell(it) }
    }
  }

  fun parseCsvRows(rawText: String): List<List<String>> {
    val clean = rawText.removePrefix("\uFEFF")
    val rows = mutableListOf<List<String>>()
    var currentRow = mutableListOf<String>()
    val field = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < clean.length) {
      val ch = clean[i]
      if (inQuotes) {
        if (ch == '"') {
          if (i + 1 < clean.length && clean[i + 1] == '"') {
            field.append('"')
            i += 2
            continue
          } else {
            inQuotes = false
          }
        } else {
          field.append(ch)
        }
      } else {
        when (ch) {
          '"' -> {
            inQuotes = true
          }
          ',' -> {
            currentRow.add(field.toString())
            field.clear()
          }
          '\r' -> {
            if (i + 1 < clean.length && clean[i + 1] == '\n') i++
            currentRow.add(field.toString())
            field.clear()
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
            currentRow = mutableListOf()
          }
          '\n' -> {
            currentRow.add(field.toString())
            field.clear()
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
            currentRow = mutableListOf()
          }
          else -> field.append(ch)
        }
      }
      i++
    }
    if (field.isNotEmpty() || currentRow.isNotEmpty()) {
      currentRow.add(field.toString())
      if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
    }
    return rows
  }

  fun prepareImport(
    rawText: String,
    existingSnapshot: VaultSnapshot,
    fileName: String = "import.csv",
    zone: ZoneId = ZoneId.systemDefault(),
  ): CsvImportPreview {
    val rows = parseCsvRows(rawText)
    if (rows.isEmpty()) {
      return CsvImportPreview(
        fileName = fileName,
        totalDataRows = 0,
        parsedEntries = emptyList(),
        rowErrors = listOf("CSV file is empty."),
        newPeopleNames = emptyList(),
        newAccountNames = emptyList(),
        newCategorySpecs = emptyList(),
        newSubCategoryLabels = emptyList(),
      )
    }

    val headerMap = buildHeaderIndex(rows.first())
    val hasRecognizedHeader = headerMap.containsKey("date") || headerMap.containsKey("amount")
    if (!hasRecognizedHeader) {
      return CsvImportPreview(
        fileName = fileName,
        totalDataRows = (rows.size - 1).coerceAtLeast(0),
        parsedEntries = emptyList(),
        rowErrors = listOf("CSV header must include at least 'Date' and 'Amount' columns."),
        newPeopleNames = emptyList(),
        newAccountNames = emptyList(),
        newCategorySpecs = emptyList(),
        newSubCategoryLabels = emptyList(),
      )
    }

    val dataRows = rows.drop(1)
    val meName = existingSnapshot.selfPerson?.name ?: "Me"
    val fallbackAccountName = existingSnapshot.accounts.firstOrNull { !it.archived }?.name
      ?: existingSnapshot.accounts.firstOrNull()?.name
      ?: "Primary Bank"

    val existingSignatures = existingSnapshot.transactions.map { tx ->
      val sub = existingSnapshot.subCategoryMap[tx.subCategoryId]
      val cat = sub?.let { existingSnapshot.categoryMap[it.categoryId] }
      buildSignature(
        timestampMillis = tx.timestamp,
        amountPaise = tx.amountPaise,
        categoryName = cat?.name.orEmpty(),
        subCategoryName = sub?.name.orEmpty(),
        fromName = tx.fromAccountId?.let { existingSnapshot.accountMap[it]?.name }.orEmpty(),
        toName = tx.toAccountId?.let { existingSnapshot.accountMap[it]?.name }.orEmpty(),
        note = tx.note,
      )
    }.toMutableSet()

    val existingPersonKeys = existingSnapshot.persons.associateBy { normalizeKey(it.name) }
    val existingAccountKeys = existingSnapshot.accounts.associateBy { normalizeKey(it.name) }
    val existingCategoryKeys = existingSnapshot.categories.associateBy {
      "${normalizeKey(it.name)}|${it.type.name}"
    }
    val existingSubKeys = existingSnapshot.subCategories.associateBy {
      val cat = existingSnapshot.categoryMap[it.categoryId]
      "${normalizeKey(cat?.name.orEmpty())}|${cat?.type?.name.orEmpty()}|${normalizeKey(it.name)}"
    }

    val parsedEntries = mutableListOf<ImportedCsvEntry>()
    val rowErrors = mutableListOf<String>()
    val newPeopleSet = linkedMapOf<String, String>()
    val newAccountSet = linkedMapOf<String, String>()
    val newCategoryMap = linkedMapOf<String, Pair<String, CategoryType>>()
    val newSubLabels = linkedSetOf<String>()

    fun cell(row: List<String>, key: String): String {
      val idx = headerMap[key] ?: return ""
      return stripFormulaEscape(row.getOrNull(idx).orEmpty().trim())
    }

    dataRows.forEachIndexed { idx, row ->
      val rowNum = idx + 2
      val rawDate = cell(row, "date")
      val timestamp = parseTimestampMillis(rawDate, zone)
      if (timestamp == null) {
        rowErrors.add("Row $rowNum: Invalid or missing date '$rawDate'.")
        return@forEachIndexed
      }

      val rawAmount = cell(row, "amount")
      val parsedAmt = parseSignedPaise(rawAmount)
      if (parsedAmt == null || parsedAmt.first <= 0L) {
        rowErrors.add("Row $rowNum: Invalid or zero amount '$rawAmount'.")
        return@forEachIndexed
      }
      val (amountPaise, wasNegativeAmount) = parsedAmt

      val rawFrom = cleanAccountName(cell(row, "from"))
      val rawTo = cleanAccountName(cell(row, "to"))
      val rawType = cell(row, "type")
      val resolvedType = resolveCategoryType(
        rawType = rawType,
        hasFrom = rawFrom.isNotBlank(),
        hasTo = rawTo.isNotBlank(),
        wasNegativeAmount = wasNegativeAmount,
      )

      var fromName: String? = rawFrom.takeIf { it.isNotBlank() }?.let { matchOrKeep(it, existingAccountKeys) }
      var toName: String? = rawTo.takeIf { it.isNotBlank() }?.let { matchOrKeep(it, existingAccountKeys) }

      val rawPerson = cleanPersonName(cell(row, "person"))
      val personName = if (rawPerson.isBlank()) meName else matchOrKeepPerson(rawPerson, existingPersonKeys)

      val rawCat = cleanLabelName(cell(row, "category"))
      val rawSub = cleanLabelName(cell(row, "subCategory"))

      val (resolvedCatName, resolvedSubName) = resolveCategoryAndSubNames(
        rawCat = rawCat,
        rawSub = rawSub,
        type = resolvedType,
        snapshot = existingSnapshot,
      )

      val rawNote = cell(row, "description").take(200)
      val important = parseBooleanFlag(cell(row, "important"))
      val rawLoanWith = cleanPersonName(cell(row, "loanWith"))
      val loanWithName = rawLoanWith.takeIf { it.isNotBlank() }?.let { matchOrKeepPerson(it, existingPersonKeys) }
      val rawLoanDir = cell(row, "loanDirection")

      val resolvedLoanDir: LoanDirection? = when (resolvedType) {
        CategoryType.LOAN -> parseLoanDirection(rawLoanDir)
          ?: if (toName != null && fromName == null) LoanDirection.GET else LoanDirection.GIVE
        CategoryType.INVESTMENT -> parseInvestmentDirection(rawLoanDir)
          ?: if (toName != null && fromName == null) LoanDirection.GET else LoanDirection.GIVE
        else -> null
      }

      // Normalize accounts by transaction type so imported rows satisfy LedgerEngine rules
      when (resolvedType) {
        CategoryType.TRANSFER -> {
          if (fromName == null || toName == null) {
            rowErrors.add("Row $rowNum: Self transfer requires both From and To accounts.")
            return@forEachIndexed
          }
          if (fromName.equals(toName, ignoreCase = true)) {
            rowErrors.add("Row $rowNum: Self transfer From and To accounts cannot be identical.")
            return@forEachIndexed
          }
        }
        CategoryType.EXPENSE -> {
          if (fromName == null && personName.equals(meName, ignoreCase = true)) {
            fromName = fallbackAccountName
          }
          toName = null
        }
        CategoryType.INCOME -> {
          toName = toName ?: fromName ?: fallbackAccountName
          fromName = null
        }
        CategoryType.INVESTMENT -> {
          if (fromName == null && toName == null) {
            fromName = fallbackAccountName
          }
          if (fromName != null && toName != null && fromName.equals(toName, ignoreCase = true)) {
            rowErrors.add("Row $rowNum: Investment From and To accounts cannot be identical.")
            return@forEachIndexed
          }
        }
        CategoryType.LOAN -> {
          if (resolvedLoanDir == LoanDirection.GET) {
            toName = toName ?: fromName
            fromName = null
          } else {
            fromName = fromName ?: toName
            toName = null
          }
          if (loanWithName == null) {
            rowErrors.add("Row $rowNum: Loan entry requires a 'Loan with' person/lender.")
            return@forEachIndexed
          }
        }
        CategoryType.INSURANCE -> {
          if (fromName == null && personName.equals(meName, ignoreCase = true)) {
            fromName = fallbackAccountName
          }
          toName = null
        }
      }

      val splitResult = parseSplitColumn(
        rawSplit = cell(row, "split"),
        expectedTotalPaise = amountPaise,
        existingPersonKeys = existingPersonKeys,
      )
      if (splitResult.error != null) {
        rowErrors.add("Row $rowNum: ${splitResult.error}")
        return@forEachIndexed
      }

      val sig = buildSignature(
        timestampMillis = timestamp,
        amountPaise = amountPaise,
        categoryName = resolvedCatName,
        subCategoryName = resolvedSubName,
        fromName = fromName.orEmpty(),
        toName = toName.orEmpty(),
        note = rawNote,
      )
      val isDup = !existingSignatures.add(sig)

      // Track newly created entities
      if (!existingPersonKeys.containsKey(normalizeKey(personName))) {
        newPeopleSet.putIfAbsent(normalizeKey(personName), personName)
      }
      if (loanWithName != null && !existingPersonKeys.containsKey(normalizeKey(loanWithName))) {
        newPeopleSet.putIfAbsent(normalizeKey(loanWithName), loanWithName)
      }
      splitResult.shares.forEach { share ->
        if (!existingPersonKeys.containsKey(normalizeKey(share.personName))) {
          newPeopleSet.putIfAbsent(normalizeKey(share.personName), share.personName)
        }
      }
      if (fromName != null && !existingAccountKeys.containsKey(normalizeKey(fromName))) {
        newAccountSet.putIfAbsent(normalizeKey(fromName), fromName)
      }
      if (toName != null && !existingAccountKeys.containsKey(normalizeKey(toName))) {
        newAccountSet.putIfAbsent(normalizeKey(toName), toName)
      }
      val catKey = "${normalizeKey(resolvedCatName)}|${resolvedType.name}"
      if (!existingCategoryKeys.containsKey(catKey)) {
        newCategoryMap.putIfAbsent(catKey, resolvedCatName to resolvedType)
      }
      val subKey = "${normalizeKey(resolvedCatName)}|${resolvedType.name}|${normalizeKey(resolvedSubName)}"
      if (!existingSubKeys.containsKey(subKey)) {
        newSubLabels.add("$resolvedCatName › $resolvedSubName")
      }

      parsedEntries.add(
        ImportedCsvEntry(
          rowNumber = rowNum,
          timestampMillis = timestamp,
          amountPaise = amountPaise,
          categoryType = resolvedType,
          categoryName = resolvedCatName,
          subCategoryName = resolvedSubName,
          fromAccountName = fromName,
          toAccountName = toName,
          personName = personName,
          important = important,
          note = rawNote,
          splitShares = splitResult.shares,
          loanWithName = loanWithName,
          loanDirection = resolvedLoanDir,
          isDuplicate = isDup,
        ),
      )
    }

    return CsvImportPreview(
      fileName = fileName,
      totalDataRows = dataRows.size,
      parsedEntries = parsedEntries,
      rowErrors = rowErrors,
      newPeopleNames = newPeopleSet.values.toList(),
      newAccountNames = newAccountSet.values.toList(),
      newCategorySpecs = newCategoryMap.values.toList(),
      newSubCategoryLabels = newSubLabels.toList(),
    )
  }

  private fun buildHeaderIndex(headerRow: List<String>): Map<String, Int> {
    val map = mutableMapOf<String, Int>()
    headerRow.forEachIndexed { index, raw ->
      val key = raw.trim().lowercase(Locale.US).replace(Regex("[_\\-]+"), " ").replace(Regex("\\s+"), " ")
      when (key) {
        "date", "timestamp", "datetime", "date & time", "date time", "transaction date", "txn date", "at" ->
          map.putIfAbsent("date", index)
        "amount", "value", "amt", "rupees", "total" ->
          map.putIfAbsent("amount", index)
        "person", "entity", "transaction by", "paid by", "who", "user", "member" ->
          map.putIfAbsent("person", index)
        "from", "from account", "from bank", "source", "account", "bank", "paid from" ->
          map.putIfAbsent("from", index)
        "to", "to account", "to bank", "destination", "received in" ->
          map.putIfAbsent("to", index)
        "category", "main category", "cat" ->
          map.putIfAbsent("category", index)
        "sub category", "subcategory", "sub", "item" ->
          map.putIfAbsent("subCategory", index)
        "type", "transaction type", "tx type", "kind" ->
          map.putIfAbsent("type", index)
        "description", "desc", "note", "notes", "memo", "narration", "remarks" ->
          map.putIfAbsent("description", index)
        "important", "star", "starred", "flagged" ->
          map.putIfAbsent("important", index)
        "split", "splits", "split shares" ->
          map.putIfAbsent("split", index)
        "loan with", "loan person", "counterparty", "lender", "borrower" ->
          map.putIfAbsent("loanWith", index)
        "loan direction", "direction" ->
          map.putIfAbsent("loanDirection", index)
      }
    }
    return map
  }

  private fun stripFormulaEscape(s: String): String {
    if (s.startsWith("'") && s.length >= 2) {
      val second = s[1]
      if (second == '=' || second == '+' || second == '-' || second == '@' || second == '\t' || second == '\r') {
        return s.substring(1)
      }
    }
    return s
  }

  fun parseTimestampMillis(raw: String, zone: ZoneId = ZoneId.systemDefault()): Long? {
    val clean = stripFormulaEscape(raw.trim()).replace(Regex("\\s+"), " ")
    if (clean.isBlank()) return null

    if (clean.all(Char::isDigit)) {
      val num = clean.toLongOrNull() ?: return null
      return when {
        clean.length >= 12 -> num
        clean.length == 10 -> num * 1000L
        else -> null
      }
    }

    for (fmt in DATE_TIME_FORMATTERS) {
      val ldt = runCatching { LocalDateTime.parse(clean, fmt) }.getOrNull()
      if (ldt != null) return ldt.atZone(zone).toInstant().toEpochMilli()
    }
    for (fmt in DATE_ONLY_FORMATTERS) {
      val ld = runCatching { LocalDate.parse(clean, fmt) }.getOrNull()
      if (ld != null) return ld.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    }
    val inst = runCatching { Instant.parse(clean) }.getOrNull()
    if (inst != null) return inst.toEpochMilli()
    return null
  }

  fun parseSignedPaise(raw: String): Pair<Long, Boolean>? {
    var clean = stripFormulaEscape(raw.trim())
    if (clean.isBlank()) return null
    clean = clean.replace("₹", "")
      .replace("$", "")
      .replace("€", "")
      .replace("£", "")
      .replace("INR", "", ignoreCase = true)
      .replace("Rs.", "", ignoreCase = true)
      .replace("Rs", "", ignoreCase = true)
      .replace(",", "")
      .replace(" ", "")
    if (clean.isBlank()) return null
    val negative = clean.startsWith("-")
    val unsigned = clean.removePrefix("-").removePrefix("+")
    val bd = unsigned.toBigDecimalOrNull() ?: return null
    val paise = bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).longValueExact()
    return paise to negative
  }

  private fun resolveCategoryType(
    rawType: String,
    hasFrom: Boolean,
    hasTo: Boolean,
    wasNegativeAmount: Boolean,
  ): CategoryType {
    val norm = rawType.trim().lowercase(Locale.US)
    return when {
      norm.contains("income") -> CategoryType.INCOME
      norm.contains("invest") -> CategoryType.INVESTMENT
      norm.contains("loan") -> CategoryType.LOAN
      norm.contains("insur") -> CategoryType.INSURANCE
      norm.contains("transfer") || norm == "transaction" -> CategoryType.TRANSFER
      norm.contains("expense") -> CategoryType.EXPENSE
      hasFrom && hasTo -> CategoryType.TRANSFER
      !hasFrom && hasTo -> CategoryType.INCOME
      wasNegativeAmount -> CategoryType.EXPENSE
      else -> CategoryType.EXPENSE
    }
  }

  private fun resolveCategoryAndSubNames(
    rawCat: String,
    rawSub: String,
    type: CategoryType,
    snapshot: VaultSnapshot,
  ): Pair<String, String> {
    if (rawCat.isNotBlank() && rawSub.isNotBlank()) {
      val catMatch = snapshot.categories.firstOrNull {
        it.type == type && normalizeKey(it.name) == normalizeKey(rawCat)
      }
      val subMatch = catMatch?.let { c ->
        snapshot.subCategories.firstOrNull {
          it.categoryId == c.id && normalizeKey(it.name) == normalizeKey(rawSub)
        }
      }
      return (catMatch?.name ?: rawCat) to (subMatch?.name ?: rawSub)
    }
    if (rawCat.isBlank() && rawSub.isNotBlank()) {
      val subMatch = snapshot.subCategories.firstOrNull { sub ->
        val cat = snapshot.categoryMap[sub.categoryId]
        cat?.type == type && normalizeKey(sub.name) == normalizeKey(rawSub)
      }
      if (subMatch != null) {
        val catName = snapshot.categoryMap[subMatch.categoryId]?.name ?: defaultCategoryName(type)
        return catName to subMatch.name
      }
      val fallbackCat = snapshot.categories.firstOrNull { it.type == type }?.name ?: defaultCategoryName(type)
      return fallbackCat to rawSub
    }
    if (rawCat.isNotBlank() && rawSub.isBlank()) {
      val catMatch = snapshot.categories.firstOrNull {
        it.type == type && normalizeKey(it.name) == normalizeKey(rawCat)
      }
      val existingSub = catMatch?.let { c ->
        snapshot.subCategories.firstOrNull { it.categoryId == c.id }?.name
      }
      return (catMatch?.name ?: rawCat) to (existingSub ?: "General")
    }

    val fallbackCat = snapshot.categories.firstOrNull { it.type == type }
    val fallbackSub = fallbackCat?.let { c -> snapshot.subCategories.firstOrNull { it.categoryId == c.id } }
    return (fallbackCat?.name ?: defaultCategoryName(type)) to (fallbackSub?.name ?: defaultSubName(type))
  }

  private fun defaultCategoryName(type: CategoryType): String = when (type) {
    CategoryType.EXPENSE -> "Expense"
    CategoryType.INCOME -> "Salary"
    CategoryType.INVESTMENT -> "Investment"
    CategoryType.LOAN -> "Loans"
    CategoryType.INSURANCE -> "Insurance"
    CategoryType.TRANSFER -> "Transaction"
  }

  private fun defaultSubName(type: CategoryType): String = when (type) {
    CategoryType.EXPENSE -> "Food"
    CategoryType.INCOME -> "Corporate"
    CategoryType.INVESTMENT -> "Mutual Funds"
    CategoryType.LOAN -> "Salary Loan"
    CategoryType.INSURANCE -> "Term / Health Policy"
    CategoryType.TRANSFER -> "Budget"
  }

  private fun parseBooleanFlag(raw: String): Boolean {
    val norm = raw.trim().lowercase(Locale.US)
    return norm == "yes" || norm == "true" || norm == "1" || norm == "y" || norm == "★" || norm == "important"
  }

  private fun parseLoanDirection(raw: String): LoanDirection? {
    val norm = raw.trim().lowercase(Locale.US)
    if (norm.isBlank()) return null
    return when {
      norm.contains("got") || norm == "get" || norm.contains("borrow") -> LoanDirection.GET
      norm.contains("gave") || norm == "give" || norm.contains("lend") -> LoanDirection.GIVE
      else -> null
    }
  }

  private fun parseInvestmentDirection(raw: String): LoanDirection? {
    val norm = raw.trim().lowercase(Locale.US)
    if (norm.isBlank()) return null
    return when {
      norm.contains("got") || norm == "get" || norm.contains("take") || norm.contains("withdraw") || norm.contains("redeem") -> LoanDirection.GET
      norm.contains("gave") || norm == "give" || norm.contains("invest") -> LoanDirection.GIVE
      else -> null
    }
  }

  private data class SplitParseOutcome(
    val shares: List<ImportedSplitSpec>,
    val error: String? = null,
  )

  private fun parseSplitColumn(
    rawSplit: String,
    expectedTotalPaise: Long,
    existingPersonKeys: Map<String, PersonEntity>,
  ): SplitParseOutcome {
    if (rawSplit.isBlank()) return SplitParseOutcome(emptyList())
    val parts = rawSplit.split(';', '|').map { it.trim() }.filter { it.isNotBlank() }
    if (parts.size < 2) {
      return SplitParseOutcome(emptyList(), "Split must include at least 2 people (e.g. 'Me: 450; Rahul: 450').")
    }
    val specs = mutableListOf<ImportedSplitSpec>()
    val seen = mutableSetOf<String>()
    for (part in parts) {
      val colon = part.lastIndexOf(':')
      if (colon <= 0 || colon >= part.lastIndex) {
        return SplitParseOutcome(emptyList(), "Invalid split entry '$part'.")
      }
      val personRaw = cleanPersonName(part.substring(0, colon))
      val amtRaw = part.substring(colon + 1)
      val amtParsed = parseSignedPaise(amtRaw)
      if (personRaw.isBlank() || amtParsed == null || amtParsed.first < 0L) {
        return SplitParseOutcome(emptyList(), "Invalid split amount in '$part'.")
      }
      val matchedPerson = matchOrKeepPerson(personRaw, existingPersonKeys)
      if (!seen.add(normalizeKey(matchedPerson))) {
        return SplitParseOutcome(emptyList(), "Duplicate person '$matchedPerson' in split.")
      }
      specs.add(ImportedSplitSpec(matchedPerson, amtParsed.first))
    }
    val sum = specs.sumOf { it.amountPaise }
    if (sum != expectedTotalPaise) {
      return SplitParseOutcome(
        emptyList(),
        "Split shares (${formatAmountForCsv(sum)}) do not match amount (${formatAmountForCsv(expectedTotalPaise)}).",
      )
    }
    return SplitParseOutcome(specs)
  }

  fun normalizeKey(name: String): String = name.trim().lowercase(Locale.US)

  private fun stripLeadingNonAsciiSymbols(raw: String): String {
    val trimmed = raw.trim()
    val idx = trimmed.indexOfFirst { it.isLetterOrDigit() }
    return if (idx > 0) trimmed.substring(idx).trim() else trimmed
  }

  private fun cleanAccountName(raw: String): String = stripLeadingNonAsciiSymbols(raw)

  private fun cleanPersonName(raw: String): String = stripLeadingNonAsciiSymbols(raw)

  private fun cleanLabelName(raw: String): String = stripLeadingNonAsciiSymbols(raw)

  private fun matchOrKeep(candidate: String, existing: Map<String, AccountEntity>): String {
    return existing[normalizeKey(candidate)]?.name ?: candidate.trim()
  }

  private fun matchOrKeepPerson(candidate: String, existing: Map<String, PersonEntity>): String {
    return existing[normalizeKey(candidate)]?.name ?: candidate.trim()
  }

  private fun buildSignature(
    timestampMillis: Long,
    amountPaise: Long,
    categoryName: String,
    subCategoryName: String,
    fromName: String,
    toName: String,
    note: String,
  ): String {
    val minuteEpoch = timestampMillis / 60_000L
    return listOf(
      minuteEpoch.toString(),
      amountPaise.toString(),
      normalizeKey(categoryName),
      normalizeKey(subCategoryName),
      normalizeKey(fromName),
      normalizeKey(toName),
      normalizeKey(note),
    ).joinToString("|")
  }

  fun buildSampleCsv(snapshot: VaultSnapshot): String {
    fun cell(v: String?): String {
      var s = v ?: ""
      if (s.startsWith("=") || s.startsWith("+") || s.startsWith("-") ||
        s.startsWith("@") || s.startsWith("\t") || s.startsWith("\r")
      ) {
        s = "'$s"
      }
      return "\"${s.replace("\"", "\"\"")}\""
    }

    val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val meName = snapshot.selfPerson?.name ?: "Me"
    val liveAccounts = snapshot.accounts.filter { !it.archived }.ifEmpty { snapshot.accounts }
    val primaryAcc = liveAccounts.firstOrNull { it.name.contains("slice", ignoreCase = true) }?.name
      ?: liveAccounts.firstOrNull()?.name
      ?: "Primary Bank"
    val secondaryAcc = liveAccounts.firstOrNull { !it.name.equals(primaryAcc, ignoreCase = true) }?.name
      ?: if (primaryAcc.equals("Wallet", ignoreCase = true)) "Savings Bank" else "Wallet"
    val loanPartner = snapshot.persons.firstOrNull { !it.isSelf }?.name ?: "Sample Entity"
    val now = System.currentTimeMillis()

    val sortedSubs = snapshot.subCategories.sortedWith(
      compareBy<SubCategoryEntity> { snapshot.categoryMap[it.categoryId]?.sortOrder ?: Int.MAX_VALUE }
        .thenBy { it.sortOrder },
    )

    val invTargetAcc = liveAccounts.firstOrNull { it.kind.isInvestmentAccount() }?.name ?: ""
    var loanToggle = 0
    val rows = sortedSubs.mapIndexed { idx, sub ->
      val cat = snapshot.categoryMap[sub.categoryId]
      val type = cat?.type ?: CategoryType.EXPENSE
      val amountPaise = 250_00L + ((idx % 12) * 125_00L)
      var fromAcc = ""
      var toAcc = ""
      var loanWith = ""
      var loanDir = ""

      when (type) {
        CategoryType.TRANSFER -> {
          fromAcc = primaryAcc
          toAcc = secondaryAcc
        }
        CategoryType.INCOME -> {
          toAcc = primaryAcc
        }
        CategoryType.INVESTMENT -> {
          fromAcc = primaryAcc
          toAcc = if (invTargetAcc.isNotBlank() && !invTargetAcc.equals(primaryAcc, ignoreCase = true)) {
            invTargetAcc
          } else ""
        }
        CategoryType.LOAN -> {
          val isBorrow = (loanToggle++ % 2 == 1)
          loanWith = loanPartner
          if (isBorrow) {
            toAcc = primaryAcc
            loanDir = LoanDirection.GET.label
          } else {
            fromAcc = primaryAcc
            loanDir = LoanDirection.GIVE.label
          }
        }
        CategoryType.EXPENSE -> {
          fromAcc = primaryAcc
          if (sub.paysLoan) {
            loanWith = loanPartner
          }
        }
        CategoryType.INSURANCE -> {
          fromAcc = primaryAcc
        }
      }

      val note = "Sample ${sub.name}"
      val dateStr = dateFmt.format(Date(now - (idx * 86_400_000L)))

      listOf(
        dateStr,
        formatAmountForCsv(amountPaise),
        meName,
        fromAcc,
        toAcc,
        cat?.name ?: "Expense",
        sub.name,
        type.label,
        note,
        if (idx % 7 == 0) "Yes" else "No",
        "",
        loanWith,
        loanDir,
      )
    }
    return "\uFEFF" + (listOf(CSV_HEADERS) + rows).joinToString("\r\n") { row ->
      row.joinToString(",") { cell(it) }
    }
  }
}

@Serializable
data class SetupPersonDto(
  val id: Long,
  val name: String,
  val icon: String = "👤",
  val isSelf: Boolean = false,
  val openingDuePaise: Long = 0L,
  val isLoanEntity: Boolean = false,
)

@Serializable
data class SetupAccountDto(
  val id: Long,
  val name: String,
  val icon: String = "🏦",
  val kind: AccountKind = AccountKind.BANK,
  val ownerPersonId: Long,
  val openingBalancePaise: Long = 0L,
  val archived: Boolean = false,
)

@Serializable
data class SetupCategoryDto(
  val id: Long,
  val name: String,
  val icon: String = "📁",
  val type: CategoryType = CategoryType.EXPENSE,
  val sortOrder: Int = 0,
  val monthlyBudgetPaise: Long = 0L,
  val allocationUsesPercent: Boolean = false,
  val budgetPercent: Double = 0.0,
)

@Serializable
data class SetupSubCategoryDto(
  val id: Long,
  val categoryId: Long,
  val name: String,
  val icon: String = "•",
  val monthlyBudgetPaise: Long = 0L,
  val needWant: NeedWantType = NeedWantType.NEED,
  val paysLoan: Boolean = false,
  val openingInvestedPaise: Long = 0L,
  val sortOrder: Int = 0,
)

@Serializable
data class SetupRecurringRuleDto(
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
  val isActive: Boolean = true,
  val endTimestamp: Long? = null,
  val isReminderOnly: Boolean = false,
)

@Serializable
data class SetupInvestmentAssetDto(
  val id: Long = 0,
  val name: String,
  val sectorType: InvestmentSectorType = InvestmentSectorType.EQUITIES,
  val subType: String = "Mutual Fund",
  val institution: String = "",
  val identifier: String? = null,
  val setupDate: Long = 0L,
  val initialPrincipalPaise: Long = 0L,
  val currentValuePaise: Long = 0L,
  val units: Double? = null,
  val notes: String? = null,
  val isActive: Boolean = true,
)

@Serializable
data class SetupLoanAccountDto(
  val id: Long = 0,
  val name: String,
  val loanType: LoanType = LoanType.PERSONAL_LOAN,
  val institution: String = "",
  val accountNumber: String? = null,
  val totalSanctionedPaise: Long = 0L,
  val currentOutstandingPaise: Long = 0L,
  val interestRate: Double = 0.0,
  val tenureMonths: Int = 12,
  val startDate: Long = 0L,
  val emiAmountPaise: Long = 0L,
  val notes: String? = null,
  val isClosed: Boolean = false,
)

@Serializable
data class SetupInsurancePolicyDto(
  val id: Long = 0,
  val policyName: String,
  val insuranceType: InsuranceType = InsuranceType.HEALTH,
  val provider: String = "",
  val policyNumber: String = "",
  val sumAssuredPaise: Long = 0L,
  val premiumAmountPaise: Long = 0L,
  val premiumFrequency: PremiumFrequency = PremiumFrequency.ANNUALLY,
  val startDate: Long = 0L,
  val dueDate: Long = 0L,
  val expiryDate: Long = 0L,
  val lastPaidDate: Long? = null,
  val notes: String? = null,
  val isActive: Boolean = true,
)

@Serializable
data class SetupConfigBackup(
  val version: Int = 1,
  val exportedAtMillis: Long = System.currentTimeMillis(),
  val persons: List<SetupPersonDto> = emptyList(),
  val accounts: List<SetupAccountDto> = emptyList(),
  val categories: List<SetupCategoryDto> = emptyList(),
  val subCategories: List<SetupSubCategoryDto> = emptyList(),
  val recurringRules: List<SetupRecurringRuleDto> = emptyList(),
  val investmentAssets: List<SetupInvestmentAssetDto> = emptyList(),
  val loanAccounts: List<SetupLoanAccountDto> = emptyList(),
  val insurancePolicies: List<SetupInsurancePolicyDto> = emptyList(),
  val savingsTargetPct: Int = 20,
  val wantsLimitPct: Int = 30,
  val emergencyMonths: Int = 6,
)

object SetupConfigCodec {
  private val json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun encode(snapshot: VaultSnapshot, settings: VaultSettingsState): String {
    val payload = SetupConfigBackup(
      version = 1,
      exportedAtMillis = System.currentTimeMillis(),
      persons = snapshot.persons.map {
        SetupPersonDto(it.id, it.name, it.icon, it.isSelf, it.openingDuePaise, it.isLoanEntity)
      },
      accounts = snapshot.accounts.map {
        SetupAccountDto(it.id, it.name, it.icon, it.kind, it.ownerPersonId, it.openingBalancePaise, it.archived)
      },
      categories = snapshot.categories.sortedBy { it.sortOrder }.map {
        SetupCategoryDto(
          id = it.id,
          name = it.name,
          icon = it.icon,
          type = it.type,
          sortOrder = it.sortOrder,
          monthlyBudgetPaise = it.monthlyBudgetPaise,
          allocationUsesPercent = it.allocationUsesPercent,
          budgetPercent = it.budgetPercent,
        )
      },
      subCategories = snapshot.subCategories.sortedBy { it.sortOrder }.map {
        SetupSubCategoryDto(
          id = it.id,
          categoryId = it.categoryId,
          name = it.name,
          icon = it.icon,
          monthlyBudgetPaise = it.monthlyBudgetPaise,
          needWant = it.needWant,
          paysLoan = it.paysLoan,
          openingInvestedPaise = it.openingInvestedPaise,
          sortOrder = it.sortOrder,
        )
      },
      recurringRules = snapshot.recurringRules.map {
        SetupRecurringRuleDto(
          title = it.title,
          amountPaise = it.amountPaise,
          subCategoryId = it.subCategoryId,
          fromAccountId = it.fromAccountId,
          toAccountId = it.toAccountId,
          personId = it.personId,
          important = it.important,
          note = it.note,
          frequency = it.frequency,
          nextDueTimestamp = it.nextDueTimestamp,
          isActive = it.isActive,
          endTimestamp = it.endTimestamp,
          isReminderOnly = it.isReminderOnly,
        )
      },
      investmentAssets = snapshot.investmentAssets.map {
        SetupInvestmentAssetDto(
          id = it.id,
          name = it.name,
          sectorType = it.sectorType,
          subType = it.subType,
          institution = it.institution,
          identifier = it.identifier,
          setupDate = it.setupDate,
          initialPrincipalPaise = it.initialPrincipalPaise,
          currentValuePaise = it.currentValuePaise,
          units = it.units,
          notes = it.notes,
          isActive = it.isActive,
        )
      },
      loanAccounts = snapshot.loanAccounts.map {
        SetupLoanAccountDto(
          id = it.id,
          name = it.name,
          loanType = it.loanType,
          institution = it.institution,
          accountNumber = it.accountNumber,
          totalSanctionedPaise = it.totalSanctionedPaise,
          currentOutstandingPaise = it.currentOutstandingPaise,
          interestRate = it.interestRate,
          tenureMonths = it.tenureMonths,
          startDate = it.startDate,
          emiAmountPaise = it.emiAmountPaise,
          notes = it.notes,
          isClosed = it.isClosed,
        )
      },
      insurancePolicies = snapshot.insurancePolicies.map {
        SetupInsurancePolicyDto(
          id = it.id,
          policyName = it.policyName,
          insuranceType = it.insuranceType,
          provider = it.provider,
          policyNumber = it.policyNumber,
          sumAssuredPaise = it.sumAssuredPaise,
          premiumAmountPaise = it.premiumAmountPaise,
          premiumFrequency = it.premiumFrequency,
          startDate = it.startDate,
          dueDate = it.dueDate,
          expiryDate = it.expiryDate,
          lastPaidDate = it.lastPaidDate,
          notes = it.notes,
          isActive = it.isActive,
        )
      },
      savingsTargetPct = settings.savingsTargetPct,
      wantsLimitPct = settings.wantsLimitPct,
      emergencyMonths = settings.emergencyMonths,
    )
    return json.encodeToString(payload)
  }

  fun decode(rawJson: String): SetupConfigBackup? {
    return runCatching {
      val parsed = json.decodeFromString<SetupConfigBackup>(rawJson)
      if (parsed.persons.isEmpty() && parsed.accounts.isEmpty() && parsed.categories.isEmpty()) null else parsed
    }.getOrNull()
  }
}
