package com.example.domain

import com.example.data.local.RecurrenceFrequency
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.TransactionEntity
import java.time.Instant
import java.time.ZoneId

data class MaterializedSchedule(
  val transactions: List<TransactionEntity>,
  val updatedRule: RecurringRuleEntity,
)

object RecurringScheduler {
  const val MAX_CATCH_UP_OCCURRENCES = 366

  fun advanceTimestamp(
    timestampMillis: Long,
    frequency: RecurrenceFrequency,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Long {
    val zoned = Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
    val next = when (frequency) {
      RecurrenceFrequency.DAILY -> zoned.plusDays(1)
      RecurrenceFrequency.WEEKLY -> zoned.plusWeeks(1)
      RecurrenceFrequency.MONTHLY -> zoned.plusMonths(1)
      RecurrenceFrequency.QUARTERLY -> zoned.plusMonths(3)
      RecurrenceFrequency.YEARLY -> zoned.plusYears(1)
    }
    return next.toInstant().toEpochMilli()
  }

  fun materializeDue(
    rule: RecurringRuleEntity,
    nowMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): MaterializedSchedule {
    if (!rule.isActive || rule.amountPaise <= 0L || rule.nextDueTimestamp > nowMillis) {
      return MaterializedSchedule(emptyList(), rule)
    }

    val generated = mutableListOf<TransactionEntity>()
    var due = rule.nextDueTimestamp
    var lastRun = rule.lastRunTimestamp

    while (due <= nowMillis && generated.size < MAX_CATCH_UP_OCCURRENCES) {
      generated.add(buildTransaction(rule = rule, timestampMillis = due))
      lastRun = due
      due = advanceTimestamp(due, rule.frequency, zoneId)
    }

    var safetySteps = 0
    while (due <= nowMillis && safetySteps < 5_000) {
      due = advanceTimestamp(due, rule.frequency, zoneId)
      safetySteps++
    }
    if (due <= nowMillis) {
      due = advanceTimestamp(nowMillis, rule.frequency, zoneId)
    }

    return MaterializedSchedule(
      transactions = generated,
      updatedRule = rule.copy(
        nextDueTimestamp = due,
        lastRunTimestamp = lastRun,
      ),
    )
  }

  fun triggerNow(
    rule: RecurringRuleEntity,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): MaterializedSchedule {
    val tx = buildTransaction(rule = rule, timestampMillis = nowMillis)
    val nextDue = if (rule.nextDueTimestamp <= nowMillis) {
      advanceTimestamp(nowMillis, rule.frequency, zoneId)
    } else {
      rule.nextDueTimestamp
    }
    return MaterializedSchedule(
      transactions = listOf(tx),
      updatedRule = rule.copy(
        nextDueTimestamp = nextDue,
        lastRunTimestamp = nowMillis,
      ),
    )
  }

  private fun buildTransaction(
    rule: RecurringRuleEntity,
    timestampMillis: Long,
  ): TransactionEntity {
    return TransactionEntity(
      id = 0L,
      timestamp = timestampMillis,
      amountPaise = rule.amountPaise,
      subCategoryId = rule.subCategoryId,
      fromAccountId = rule.fromAccountId,
      toAccountId = rule.toAccountId,
      personId = rule.personId,
      important = rule.important,
      note = rule.note.ifBlank { rule.title },
      recurringRuleId = rule.id,
    )
  }
}
