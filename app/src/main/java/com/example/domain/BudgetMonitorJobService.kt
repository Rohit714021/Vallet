package com.example.domain

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.ObsidianVaultApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BudgetMonitorJobService : JobService() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var activeJob: Job? = null

  override fun onStartJob(params: JobParameters?): Boolean {
    activeJob?.cancel()
    activeJob = serviceScope.launch {
      try {
        val app = applicationContext as? ObsidianVaultApp
        app?.repository?.processDueRecurringRules()
        BudgetAlertMonitor.checkAndNotify(applicationContext)
      } finally {
        jobFinished(params, false)
      }
    }
    return true
  }

  override fun onStopJob(params: JobParameters?): Boolean {
    activeJob?.cancel()
    return true
  }

  companion object {
    private const val JOB_ID = 4102
    private const val INTERVAL_MS = 15L * 60L * 1000L

    fun schedulePeriodic(context: Context) {
      val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
      if (scheduler.getPendingJob(JOB_ID) != null) return
      val component = ComponentName(context, BudgetMonitorJobService::class.java)
      val jobInfo = JobInfo.Builder(JOB_ID, component)
        .setPeriodic(INTERVAL_MS)
        .setRequiresBatteryNotLow(false)
        .build()
      scheduler.schedule(jobInfo)
    }
  }
}
