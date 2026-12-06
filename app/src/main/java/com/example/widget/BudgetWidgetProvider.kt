package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.ObsidianDatabase
import com.example.data.prefs.CurrencyFormatter
import com.example.data.prefs.VaultCurrency
import com.example.data.prefs.VaultPreferences
import com.example.domain.BudgetEngine
import com.example.domain.VaultSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BudgetWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    if (appWidgetIds.isEmpty()) return
    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val db = ObsidianDatabase.getInstance(context)
        val currency = runCatching {
          VaultPreferences(context).settingsFlow.first().currency
        }.getOrDefault(VaultCurrency.INR)

        val snapshot = VaultSnapshot(
          persons = db.personDao().getAllOnce(),
          accounts = db.accountDao().getAllOnce(),
          categories = db.categoryDao().getAllOnce(),
          subCategories = db.subCategoryDao().getAllOnce(),
          transactions = db.transactionDao().getAllOnce(),
        )

        val metrics = BudgetEngine.todayWidgetMetrics(snapshot)
        val openEntryIntent = Intent(context, MainActivity::class.java).apply {
          action = ACTION_OPEN_ENTRY
          putExtra(EXTRA_OPEN_ENTRY, true)
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
          context,
          WIDGET_CLICK_REQUEST_CODE,
          openEntryIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val leftMonthText = when {
          metrics.monthlyBudgetPaise <= 0L -> CurrencyFormatter.formatPaise(0L, currency)
          metrics.leftThisMonthPaise < 0L -> "${CurrencyFormatter.formatPaise(-metrics.leftThisMonthPaise, currency)} over"
          else -> CurrencyFormatter.formatPaise(metrics.leftThisMonthPaise, currency)
        }

        val leftMonthColor = when {
          metrics.monthlyBudgetPaise <= 0L -> Color.parseColor("#A3A3AE")
          metrics.leftThisMonthPaise < 0L -> Color.parseColor("#FF7B72")
          else -> Color.parseColor("#4CC38A")
        }

        val monthBudgetSubText = if (metrics.monthlyBudgetPaise > 0L) {
          "of ${CurrencyFormatter.formatPaise(metrics.monthlyBudgetPaise, currency)} budget"
        } else {
          "Budget not set"
        }

        val todayBudgetText = if (metrics.dailyBudgetPaise > 0L) {
          "Plan: ${CurrencyFormatter.formatPaise(metrics.dailyBudgetPaise, currency)}/d"
        } else {
          "Plan: ${CurrencyFormatter.formatPaise(0L, currency)}/d"
        }

        val leftTodayText = when {
          metrics.dailyBudgetPaise <= 0L -> CurrencyFormatter.formatPaise(0L, currency)
          metrics.leftTodayPaise < 0L -> "${CurrencyFormatter.formatPaise(-metrics.leftTodayPaise, currency)} over"
          else -> CurrencyFormatter.formatPaise(metrics.leftTodayPaise, currency)
        }

        val leftColor = when {
          metrics.dailyBudgetPaise <= 0L -> Color.parseColor("#A3A3AE")
          metrics.leftTodayPaise < 0L -> Color.parseColor("#FF7B72")
          else -> Color.parseColor("#4CC38A")
        }

        val starredLabel = if (metrics.starredCountThisMonth == 1) {
          "★ 1 starred"
        } else {
          "★ ${metrics.starredCountThisMonth} starred"
        }

        appWidgetIds.forEach { widgetId ->
          val views = RemoteViews(context.packageName, R.layout.widget_budget_today).apply {
            setTextViewText(R.id.widget_left_month, leftMonthText)
            setTextColor(R.id.widget_left_month, leftMonthColor)
            setTextViewText(R.id.widget_month_budget_sub, monthBudgetSubText)
            setTextViewText(R.id.widget_today_budget, todayBudgetText)
            setTextViewText(R.id.widget_left_today, leftTodayText)
            setTextColor(R.id.widget_left_today, leftColor)
            setTextViewText(R.id.widget_starred_badge, starredLabel)
            setOnClickPendingIntent(R.id.widget_root, openPendingIntent)
          }
          appWidgetManager.updateAppWidget(widgetId, views)
        }
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    const val ACTION_OPEN_ENTRY = "com.example.action.OPEN_ENTRY"
    const val EXTRA_OPEN_ENTRY = "com.example.extra.OPEN_ENTRY"
    private const val WIDGET_CLICK_REQUEST_CODE = 4041

    fun requestRefresh(context: Context) {
      runCatching {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val component = ComponentName(appContext, BudgetWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isNotEmpty()) {
          val updateIntent = Intent(appContext, BudgetWidgetProvider::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
          }
          appContext.sendBroadcast(updateIntent)
        }
      }
    }
  }
}
