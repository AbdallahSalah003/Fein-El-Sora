package com.example.feinelsora.index

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

object IndexingScheduler {
  const val ON_DEMAND_WORK_NAME = "photo_indexing"
  const val PERIODIC_WORK_NAME = "photo_indexing_periodic"

  private const val BACKOFF_SECONDS = 30L
  private const val PERIODIC_INTERVAL_HOURS = 24L

  fun scheduleOnDemand(context: Context) {
    if (!PhotoPermissions.hasAnyAccess(context)) return
    val request =
      OneTimeWorkRequestBuilder<PhotoIndexWorker>()
        .setInputData(workDataOf(PhotoIndexWorker.KEY_SHOW_NOTIFICATION to true))
        .setBackoffCriteria(
          BackoffPolicy.EXPONENTIAL,
          BACKOFF_SECONDS,
          TimeUnit.SECONDS,
        )
        .build()
    WorkManager.getInstance(context.applicationContext)
      .enqueueUniqueWork(ON_DEMAND_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
  }

  fun ensurePeriodicScheduled(context: Context) {
    val constraints =
      Constraints.Builder()
        .setRequiresCharging(true)
        .setRequiresBatteryNotLow(true)
        .build()
    val request =
      PeriodicWorkRequestBuilder<PhotoIndexWorker>(
          PERIODIC_INTERVAL_HOURS,
          TimeUnit.HOURS,
        )
        .setConstraints(constraints)
        .setInputData(workDataOf(PhotoIndexWorker.KEY_SHOW_NOTIFICATION to false))
        .setBackoffCriteria(
          BackoffPolicy.EXPONENTIAL,
          BACKOFF_SECONDS,
          TimeUnit.SECONDS,
        )
        .build()
    WorkManager.getInstance(context.applicationContext)
      .enqueueUniquePeriodicWork(
        PERIODIC_WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request,
      )
  }
}
