package com.example.domain

import com.example.data.local.AccountEntity
import com.example.data.local.CategoryEntity
import com.example.data.local.CategoryType
import com.example.data.local.InsurancePolicyEntity
import com.example.data.local.InvestmentAssetEntity
import com.example.data.local.LoanAccountEntity
import com.example.data.local.LoanDirection
import com.example.data.local.PersonEntity
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.SplitCodec
import com.example.data.local.SplitShare
import com.example.data.local.SubCategoryEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.ValuationEntity
import com.example.data.local.isInvestmentAccount
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

data class VaultSnapshot(
  val persons: List<PersonEntity> = emptyList(),
  val accounts: List<AccountEntity> = emptyList(),
  val categories: List<CategoryEntity> = emptyList(),
  val subCategories: List<SubCategoryEntity> = emptyList(),
  val transactions: List<TransactionEntity> = emptyList(),
  val valuations: List<ValuationEntity> = emptyList(),
  val recurringRules: List<RecurringRuleEntity> = emptyList(),
  val investmentAssets: List<InvestmentAssetEntity> = emptyList(),
  val loanAccounts: List<LoanAccountEntity> = emptyList(),
  val insurancePolicies: List<InsurancePolicyEntity> = emptyList(),
) {
  val personMap: Map<Long, PersonEntity> = persons.associateBy { it.id }
  val accountMap: Map<Long, AccountEntity> = accounts.associateBy { it.id }
  val categoryMap: Map<Long, CategoryEntity> = categories.associateBy { it.id }
  val subCategoryMap: Map<Long, SubCategoryEntity> = subCategories.associateBy { it.id }
  val investmentAssetMap: Map<Long, InvestmentAssetEntity> = investmentAssets.associateBy { it.id }
  val loanAccountMap: Map<Long, LoanAccountEntity> = loanAccounts.associateBy { it.id }
  val insurancePolicyMap: Map<Long, InsurancePolicyEntity> = insurancePolicies.associateBy { it.id }
  val selfPerson: PersonEntity? = persons.firstOrNull { it.isSelf } ?: persons.firstOrNull()
}

data class DebtDelta(
  val debtorId: Long,
  val creditorId: Long,
  val amountPaise: Long,
)

data class AccountMove(
  val accountId: Long,
  val deltaPaise: Long,
)

data class TransactionEffect(
  val type: CategoryType?,
  val moves: List<AccountMove>,
  val debts: List<DebtDelta>,
  val mySharePaise: Long,
)

object LedgerEngine {

  fun typeOf(snapshot: VaultSnapshot, subCategoryId: Long): CategoryType? {
    val sub = snapshot.subCategoryMap[subCategoryId] ?: return null
    return snapshot.categoryMap[sub.categoryId]?.type
  }

  fun loanPartyId(snapshot: VaultSnapshot, tx: TransactionEntity): Long {
    val accountId = if (tx.loanDirection == LoanDirection.GIVE) tx.fromAccountId else tx.toAccountId
    val account = accountId?.let { snapshot.accountMap[it] }
    return account?.ownerPersonId ?: tx.personId
  }

  fun isInvestmentWithdrawal(snapshot: VaultSnapshot, tx: TransactionEntity): Boolean {
    if (typeOf(snapshot, tx.subCategoryId) != CategoryType.INVESTMENT) return false
    if (tx.loanDirection == LoanDirection.GET) return true
    if (tx.loanDirection == LoanDirection.GIVE) return false
    val fromAcc = tx.fromAccountId?.let { snapshot.accountMap[it] }
    val toAcc = tx.toAccountId?.let { snapshot.accountMap[it] }
    if (tx.fromAccountId == null && tx.toAccountId != null) return true
    if (fromAcc != null && fromAcc.kind.isInvestmentAccount() && (toAcc == null || !toAcc.kind.isInvestmentAccount())) {
      return true
    }
    return false
  }

  fun effect(snapshot: VaultSnapshot, tx: TransactionEntity): TransactionEffect {
    val me = snapshot.selfPerson?.id ?: tx.personId
    val sub = snapshot.subCategoryMap[tx.subCategoryId]
    val type = sub?.let { snapshot.categoryMap[it.categoryId]?.type }
    val fromAcc = tx.fromAccountId?.let { snapshot.accountMap[it] }
    val toAcc = tx.toAccountId?.let { snapshot.accountMap[it] }

    val moves = mutableListOf<AccountMove>()
    val debts = mutableListOf<DebtDelta>()
    var myShare = 0L

    fun owe(debtor: Long?, creditor: Long?, amount: Long) {
      if (debtor != null && creditor != null && debtor != creditor && amount != 0L) {
        debts.add(DebtDelta(debtor, creditor, amount))
      }
    }

    if (fromAcc != null) moves.add(AccountMove(fromAcc.id, -tx.amountPaise))
    if (toAcc != null) moves.add(AccountMove(toAcc.id, tx.amountPaise))

    when (type) {
      CategoryType.TRANSFER -> {
        if (fromAcc != null && toAcc != null) {
          owe(toAcc.ownerPersonId, fromAcc.ownerPersonId, tx.amountPaise)
        }
        myShare = tx.amountPaise
      }
      CategoryType.EXPENSE -> {
        val payer = fromAcc?.ownerPersonId ?: tx.personId
        val splitShares = SplitCodec.decode(tx.splitJson)
        val shares = if (splitShares.isNotEmpty()) {
          splitShares
        } else {
          listOf(SplitShare(personId = me, amountPaise = tx.amountPaise))
        }
        for (share in shares) {
          owe(share.personId, payer, share.amountPaise)
          if (share.personId == me) myShare += share.amountPaise
        }
        if (sub?.paysLoan == true && tx.loanPersonId != null) {
          owe(tx.loanPersonId, payer, myShare)
        }
      }
      CategoryType.INCOME -> {
        if (toAcc != null) {
          owe(toAcc.ownerPersonId, me, tx.amountPaise)
        }
        myShare = tx.amountPaise
      }
      CategoryType.INVESTMENT -> {
        if (fromAcc != null) owe(me, fromAcc.ownerPersonId, tx.amountPaise)
        if (toAcc != null) owe(toAcc.ownerPersonId, me, tx.amountPaise)
        myShare = tx.amountPaise
      }
      CategoryType.LOAN -> {
        val party = loanPartyId(snapshot, tx)
        if (tx.loanDirection == LoanDirection.GIVE) {
          owe(tx.loanPersonId, party, tx.amountPaise)
        } else {
          owe(party, tx.loanPersonId, tx.amountPaise)
        }
        myShare = if (party == me) tx.amountPaise else 0L
      }
      CategoryType.INSURANCE -> {
        val payer = fromAcc?.ownerPersonId ?: tx.personId
        owe(me, payer, tx.amountPaise)
        myShare = tx.amountPaise
      }
      null -> Unit
    }

    return TransactionEffect(type, moves, debts, myShare)
  }

  fun upTo(snapshot: VaultSnapshot, asOfMillis: Long?): List<TransactionEntity> {
    return if (asOfMillis == null) snapshot.transactions
    else snapshot.transactions.filter { it.timestamp <= asOfMillis }
  }

  fun balances(snapshot: VaultSnapshot, asOfMillis: Long? = null): Map<Long, Long> {
    val out = snapshot.accounts.associate { it.id to it.openingBalancePaise }.toMutableMap()
    for (tx in upTo(snapshot, asOfMillis)) {
      for (move in effect(snapshot, tx).moves) {
        out[move.accountId] = (out[move.accountId] ?: 0L) + move.deltaPaise
      }
    }
    return out
  }

  fun dues(snapshot: VaultSnapshot, asOfMillis: Long? = null): List<DebtDelta> {
    val me = snapshot.selfPerson?.id ?: return emptyList()
    val net = linkedMapOf<Pair<Long, Long>, Long>()

    fun add(debtor: Long, creditor: Long, amount: Long) {
      if (debtor == creditor || amount == 0L) return
      val flip = debtor > creditor
      val key = if (flip) creditor to debtor else debtor to creditor
      net[key] = (net[key] ?: 0L) + if (flip) -amount else amount
    }

    for (person in snapshot.persons) {
      if (!person.isSelf && person.openingDuePaise != 0L) {
        add(person.id, me, person.openingDuePaise)
      }
    }
    for (tx in upTo(snapshot, asOfMillis)) {
      for (d in effect(snapshot, tx).debts) {
        add(d.debtorId, d.creditorId, d.amountPaise)
      }
    }

    return net.entries.mapNotNull { (pair, amount) ->
      when {
        amount > 0L -> DebtDelta(pair.first, pair.second, amount)
        amount < 0L -> DebtDelta(pair.second, pair.first, -amount)
        else -> null
      }
    }.sortedByDescending { it.amountPaise }
  }

  fun validate(snapshot: VaultSnapshot, tx: TransactionEntity): String? {
    val me = snapshot.selfPerson?.id
    val type = typeOf(snapshot, tx.subCategoryId) ?: return "Choose a sub category."
    if (tx.amountPaise <= 0L) return "Enter an amount above zero."
    if (!snapshot.personMap.containsKey(tx.personId)) return "Choose the entity."
    if (tx.fromAccountId != null && !snapshot.accountMap.containsKey(tx.fromAccountId)) return "Choose a valid source account."
    if (tx.toAccountId != null && !snapshot.accountMap.containsKey(tx.toAccountId)) return "Choose a valid destination account."
    if (tx.loanPersonId != null && !snapshot.personMap.containsKey(tx.loanPersonId)) return "Choose who the loan is with."

    when (type) {
      CategoryType.TRANSFER -> {
        if (tx.fromAccountId == null || tx.toAccountId == null) return "Choose both accounts for a self transfer."
        if (tx.fromAccountId == tx.toAccountId) return "The two accounts must be different."
      }
      CategoryType.EXPENSE -> {
        if (tx.fromAccountId == null && tx.personId == me) {
          return "Choose an account, or pick the other entity who paid."
        }
      }
      CategoryType.INCOME -> {
        if (tx.toAccountId == null) return "Choose the receiving account."
      }
      CategoryType.INVESTMENT -> {
        if (tx.fromAccountId == null && tx.toAccountId == null) return "Choose an account."
        if (tx.fromAccountId != null && tx.fromAccountId == tx.toAccountId) {
          return "The two accounts must be different."
        }
      }
      CategoryType.LOAN -> {
        if (tx.linkedLoanId == null) {
          if (tx.loanPersonId == null) return "Choose who the loan is with or select a loan account."
          if (tx.loanPersonId == loanPartyId(snapshot, tx)) return "The loan must be between two different entities."
        }
      }
      CategoryType.INSURANCE -> {
        if (tx.fromAccountId == null && tx.personId == me) {
          return "Choose an account, or pick the other entity who paid."
        }
      }
    }

    val shares = SplitCodec.decode(tx.splitJson)
    if (tx.splitJson != null) {
      if (shares.size < 2) return "A split needs at least 2 entities."
      if (shares.any { !snapshot.personMap.containsKey(it.personId) }) return "Choose every entity in the split."
      if (shares.map { it.personId }.toSet().size != shares.size) return "Each entity can appear only once in a split."
      if (shares.any { it.amountPaise < 0L }) return "Check the split amounts."
      if (shares.sumOf { it.amountPaise } != tx.amountPaise) return "Split shares must add up to the total."
    }

    return null
  }

  fun equalShares(totalPaise: Long, count: Int): List<Long> {
    if (count <= 0) return emptyList()
    val safeTotal = totalPaise.coerceAtLeast(0L)
    val base = safeTotal / count
    val remainder = safeTotal - base * count
    return List(count) { idx -> base + if (idx < remainder) 1L else 0L }
  }

  fun yearMonthOf(timestampMillis: Long): YearMonth {
    return Instant.ofEpochMilli(timestampMillis).atZone(ZoneId.systemDefault()).let {
      YearMonth.of(it.year, it.monthValue)
    }
  }

  fun monthEndMillis(ym: YearMonth): Long {
    return ym.atEndOfMonth().atTime(23, 59, 59, 999_000_000)
      .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
  }
}
