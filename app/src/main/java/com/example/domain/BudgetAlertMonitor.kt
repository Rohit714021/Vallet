package com.example.domain

import android.content.Context
import com.example.data.local.CategoryType
import com.example.data.local.ObsidianDatabase
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.data.prefs.VaultPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.YearMonth
import kotlin.math.roundToLong

data class SubCategoryBudgetAlert(
  val key: String,
  val notificationId: Int,
  val subCategoryId: Long,
  val thresholdPct: Int,
  val actualPct: Int,
  val title: String,
  val message: String,
)

data class BudgetAlertEvaluation(
  val alertsToPost: List<SubCategoryBudgetAlert>,
  val updatedNotifiedKeys: Set<String>,
)

object BudgetAlertMonitor {

  private val monitorMutex = Mutex()

  fun evaluateSubCategoryBudgetAlerts(
    snapshot: VaultSnapshot,
    ym: YearMonth,
    currency: VaultCurrency,
    alreadyNotifiedKeys: Set<String>,
  ): BudgetAlertEvaluation {
    val ymPrefix = "$ym:"
    val rows = BudgetEngine.monthRows(snapshot, ym)
    val alerts = mutableListOf<SubCategoryBudgetAlert>()
    val currentMonthActiveKeys = mutableSetOf<String>()

    for (row in rows) {
      val type = row.category.type
      if (type != CategoryType.EXPENSE && type != CategoryType.LOAN) continue

      for (subRow in row.subs) {
        val budget = subRow.budgetPaise
        val actual = subRow.actualPaise
        if (budget <= 0L || actual <= 0L) continue

        val key80 = "${ym}:${subRow.sub.id}:80"
        val key100 = "${ym}:${subRow.sub.id}:100"
        val actualPct = ((actual * 100.0) / budget.toDouble()).roundToLong().toInt()
        val reached100 = actual >= budget
        val reached80 = actual * 100L >= budget * 80L

        if (reached100) {
          currentMonthActiveKeys.add(key80)
          currentMonthActiveKeys.add(key100)
          if (key100 !in alreadyNotifiedKeys) {
            val isOver = actual > budget
            val title = if (isOver) {
              "⚠ Budget exceeded: ${subRow.sub.icon} ${subRow.sub.name}"
            } else {
              "⚠ 100% budget reached: ${subRow.sub.icon} ${subRow.sub.name}"
            }
            val overPart = if (isOver) {
              " (over by ${CurrencyFormatter.formatPaise(actual - budget, currency)})"
            } else {
              ""
            }
            val rawPct = (actual * 100.0) / budget.toDouble()
            val pctText = CurrencyFormatter.formatPercent(rawPct)
            val msg = "Spent ${CurrencyFormatter.formatPaise(actual, currency)} of " +
              "${CurrencyFormatter.formatPaise(budget, currency)} ($pctText$overPart) in ${row.category.name}."
            alerts.add(
              SubCategoryBudgetAlert(
                key = key100,
                notificationId = ((subRow.sub.id.toInt() and 0x07FFFFFF) * 10) + 2,
                subCategoryId = subRow.sub.id,
                thresholdPct = 100,
                actualPct = actualPct,
                title = title,
                message = msg,
              ),
            )
          }
        } else if (reached80) {
          currentMonthActiveKeys.add(key80)
          if (key80 !in alreadyNotifiedKeys) {
            val left = (budget - actual).coerceAtLeast(0L)
            val pctText = CurrencyFormatter.formatPercent((actual * 100.0) / budget.toDouble())
            val title = "◔ $pctText budget used: ${subRow.sub.icon} ${subRow.sub.name}"
            val msg = "${CurrencyFormatter.formatPaise(actual, currency)} of " +
              "${CurrencyFormatter.formatPaise(budget, currency)} used in ${row.category.name} " +
              "(${CurrencyFormatter.formatPaise(left, currency)} left)."
            alerts.add(
              SubCategoryBudgetAlert(
                key = key80,
                notificationId = ((subRow.sub.id.toInt() and 0x07FFFFFF) * 10) + 1,
                subCategoryId = subRow.sub.id,
                thresholdPct = 80,
                actualPct = actualPct,
                title = title,
                message = msg,
              ),
            )
          }
        }
      }
    }

    // Keep previous month keys pruned while preserving active keys for current month
    val updatedKeys = alreadyNotifiedKeys
      .filter { it.startsWith(ymPrefix) && it in currentMonthActiveKeys }
      .toMutableSet()
      .apply { addAll(currentMonthActiveKeys) }

    return BudgetAlertEvaluation(
      alertsToPost = alerts,
      updatedNotifiedKeys = updatedKeys,
    )
  }

  suspend fun checkAndNotify(
    context: Context,
    ym: YearMonth = YearMonth.now(),
  ): List<SubCategoryBudgetAlert> = monitorMutex.withLock {
    withContext(Dispatchers.IO) {
      val database = ObsidianDatabase.getInstance(context.applicationContext)
      val snapshot = VaultSnapshot(
        persons = database.personDao().getAllOnce(),
        accounts = database.accountDao().getAllOnce(),
        categories = database.categoryDao().getAllOnce(),
        subCategories = database.subCategoryDao().getAllOnce(),
        transactions = database.transactionDao().getAllOnce(),
        valuations = database.valuationDao().getAllOnce(),
        recurringRules = database.recurringRuleDao().getAllOnce(),
      )
      val prefs = VaultPreferences(context.applicationContext)
      val settings = prefs.getCurrentSettings()
      val notified = prefs.getNotifiedBudgetAlerts()

      val evaluation = evaluateSubCategoryBudgetAlerts(
        snapshot = snapshot,
        ym = ym,
        currency = settings.currency,
        alreadyNotifiedKeys = notified,
      )

      if (evaluation.updatedNotifiedKeys != notified) {
        prefs.setNotifiedBudgetAlerts(evaluation.updatedNotifiedKeys)
      }

      if (evaluation.alertsToPost.isNotEmpty()) {
        val helper = NotificationHelper(context.applicationContext)
        evaluation.alertsToPost.forEach { alert ->
          helper.postBudgetAlert(
            title = alert.title,
            message = alert.message,
            notificationId = alert.notificationId,
          )
        }
      }
      evaluation.alertsToPost
    }
  }
}
