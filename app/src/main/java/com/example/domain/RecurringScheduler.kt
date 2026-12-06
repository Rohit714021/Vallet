package com.example.domain

import com.example.data.local.RecurrenceFrequency
import com.example.data.local.RecurringRuleEntity
import com.example.data.local.TransactionEntity
import java.time.Instant
import java.time.ZoneId

data class MaterializedSchedule(
  val transactions: List<TransactionEntity>,
  val updatedRule: RecurringRuleEntity,
  val dueTimestamps: List<Long> = emptyList(),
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
    if (!rule.isActive || rule.amountPaise <= 0L) {
      return MaterializedSchedule(emptyList(), rule)
    }
    val endCap = rule.endTimestamp
    if (endCap != null && rule.nextDueTimestamp > endCap) {
      return MaterializedSchedule(emptyList(), rule.copy(isActive = false))
    }
    if (rule.nextDueTimestamp > nowMillis) {
      return MaterializedSchedule(emptyList(), rule)
    }

    val cutoff = if (endCap != null) minOf(nowMillis, endCap) else nowMillis
    val generated = mutableListOf<TransactionEntity>()
    val dueTimes = mutableListOf<Long>()
    var due = rule.nextDueTimestamp
    var lastRun = rule.lastRunTimestamp

    while (due <= cutoff && dueTimes.size < MAX_CATCH_UP_OCCURRENCES) {
      dueTimes.add(due)
      if (!rule.isReminderOnly) {
        generated.add(buildTransaction(rule = rule, timestampMillis = due))
      }
      lastRun = due
      due = advanceTimestamp(due, rule.frequency, zoneId)
    }

    var safetySteps = 0
    while (due <= cutoff && safetySteps < 5_000) {
      due = advanceTimestamp(due, rule.frequency, zoneId)
      safetySteps++
    }
    if (due <= cutoff) {
      due = advanceTimestamp(cutoff, rule.frequency, zoneId)
    }

    val stillActive = endCap == null || due <= endCap
    return MaterializedSchedule(
      transactions = generated,
      updatedRule = rule.copy(
        nextDueTimestamp = due,
        lastRunTimestamp = lastRun,
        isActive = stillActive,
      ),
      dueTimestamps = dueTimes,
    )
  }

  fun triggerNow(
    rule: RecurringRuleEntity,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): MaterializedSchedule {
    val tx = if (rule.isReminderOnly) null else buildTransaction(rule = rule, timestampMillis = nowMillis)
    val nextDue = if (rule.nextDueTimestamp <= nowMillis) {
      advanceTimestamp(nowMillis, rule.frequency, zoneId)
    } else {
      rule.nextDueTimestamp
    }
    val stillActive = rule.endTimestamp == null || nextDue <= rule.endTimestamp
    return MaterializedSchedule(
      transactions = listOfNotNull(tx),
      updatedRule = rule.copy(
        nextDueTimestamp = nextDue,
        lastRunTimestamp = nowMillis,
        isActive = stillActive,
      ),
      dueTimestamps = listOf(nowMillis),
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

object BulkEntryGenerator {
  const val MAX_BULK_OCCURRENCES = 1000

  fun generateOccurrences(
    fromMillis: Long,
    toMillis: Long,
    frequency: RecurrenceFrequency,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): List<Long> {
    val start = minOf(fromMillis, toMillis)
    val end = maxOf(fromMillis, toMillis)
    val startZoned = Instant.ofEpochMilli(start).atZone(zoneId)
    val out = mutableListOf<Long>()
    var step = 0L
    while (out.size < MAX_BULK_OCCURRENCES) {
      val nextZoned = when (frequency) {
        RecurrenceFrequency.DAILY -> startZoned.plusDays(step)
        RecurrenceFrequency.WEEKLY -> startZoned.plusWeeks(step)
        RecurrenceFrequency.MONTHLY -> startZoned.plusMonths(step)
        RecurrenceFrequency.QUARTERLY -> startZoned.plusMonths(step * 3L)
        RecurrenceFrequency.YEARLY -> startZoned.plusYears(step)
      }
      val ts = nextZoned.toInstant().toEpochMilli()
      if (ts > end) break
      out.add(ts)
      step++
    }
    return out
  }

  fun generateTransactions(
    fromMillis: Long,
    toMillis: Long,
    frequency: RecurrenceFrequency,
    template: TransactionEntity,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): List<TransactionEntity> {
    return generateOccurrences(fromMillis, toMillis, frequency, zoneId).map { ts ->
      template.copy(
        id = 0L,
        timestamp = ts,
        recurringRuleId = null,
      )
    }
  }
}
