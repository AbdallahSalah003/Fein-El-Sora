package com.example.feinelsora.index

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.feinelsora.MainActivity
import com.example.feinelsora.R
import kotlinx.coroutines.CancellationException

class PhotoIndexWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
  override suspend fun doWork(): Result {
    val showNotification = inputData.getBoolean(KEY_SHOW_NOTIFICATION, true)
    val notificationManager = applicationContext.getSystemService(NotificationManager::class.java)
    var foregroundStarted = false

    if (showNotification && notificationManager != null) {
      try {
        ensureNotificationChannel(notificationManager)
        val initialNotification = buildNotification(IndexingState(phase = IndexingPhase.SCANNING))
        val foregroundInfo =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
              NOTIFICATION_ID,
              initialNotification,
              ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
          } else {
            ForegroundInfo(NOTIFICATION_ID, initialNotification)
          }
        setForeground(foregroundInfo)
        foregroundStarted = true
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "Couldn't start foreground notification", e)
      }
    }

    val coordinator = IndexingCoordinator(applicationContext)
    val outcome =
      try {
        coordinator.run { state ->
          updateProgress(state)
          if (foregroundStarted && notificationManager != null) {
            try {
              notificationManager.notify(NOTIFICATION_ID, buildNotification(state))
            } catch (e: Exception) {
              Log.w(LOG_TAG, "Couldn't update indexing notification", e)
            }
          }
        }
      } catch (e: CancellationException) {
        IndexingStateStore.getInstance().update { state ->
          if (state.phase == IndexingPhase.SCANNING || state.phase == IndexingPhase.INDEXING) {
            state.copy(phase = IndexingPhase.IDLE, pauseReason = null)
          } else {
            state
          }
        }
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Photo indexing worker failed", e)
        IndexingStateStore.getInstance().update {
          it.copy(phase = IndexingPhase.ERROR, error = IndexingError.INDEXING_FAILED)
        }
        IndexingOutcome.Failed(IndexingError.INDEXING_FAILED, e)
      }

    return when (outcome) {
      is IndexingOutcome.Completed -> Result.success()
      is IndexingOutcome.Paused -> Result.retry()
      IndexingOutcome.PermissionMissing -> Result.success()
      is IndexingOutcome.Failed -> Result.failure()
    }
  }

  private suspend fun updateProgress(state: IndexingState) {
    setProgress(
      workDataOf(
        KEY_PHASE to state.phase.name,
        KEY_INDEXED to state.indexedCount,
        KEY_PROCESSED to state.processedCount,
        KEY_TOTAL to state.totalCount,
        KEY_FAILED to state.failedCount,
      )
    )
  }

  private fun ensureNotificationChannel(notificationManager: NotificationManager) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
            CHANNEL_ID,
            applicationContext.getString(R.string.indexing_notification_channel),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply {
            description = applicationContext.getString(R.string.indexing_notification_channel)
            setShowBadge(false)
          }
      notificationManager.createNotificationChannel(channel)
    }
  }

  private fun buildNotification(state: IndexingState): Notification {
    val text =
      when (state.phase) {
        IndexingPhase.SCANNING ->
          applicationContext.getString(R.string.indexing_notification_scanning)
        IndexingPhase.INDEXING ->
          if (state.totalCount > 0) {
            applicationContext.getString(
              R.string.indexing_notification_progress,
              state.processedCount.coerceIn(0, state.totalCount),
              state.totalCount,
            )
          } else {
            applicationContext.getString(R.string.indexing_notification_title)
          }
        IndexingPhase.PAUSED ->
          applicationContext.getString(R.string.indexing_notification_paused)
        else -> applicationContext.getString(R.string.indexing_notification_title)
      }
    val builder =
      NotificationCompat.Builder(applicationContext, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(applicationContext.getString(R.string.indexing_notification_title))
        .setContentText(text)
        .setOnlyAlertOnce(true)
        .setOngoing(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setContentIntent(openAppPendingIntent())
    if (state.totalCount > 0) {
      builder.setProgress(
        state.totalCount,
        state.processedCount.coerceIn(0, state.totalCount),
        false,
      )
    } else {
      builder.setProgress(0, 0, true)
    }
    return builder.build()
  }

  private fun openAppPendingIntent(): PendingIntent {
    val intent =
      Intent(applicationContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    return PendingIntent.getActivity(
      applicationContext,
      0,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  companion object {
    const val KEY_SHOW_NOTIFICATION = "show_notification"
    const val KEY_PHASE = "phase"
    const val KEY_INDEXED = "indexed"
    const val KEY_PROCESSED = "processed"
    const val KEY_TOTAL = "total"
    const val KEY_FAILED = "failed"

    private const val LOG_TAG = "PhotoIndexWorker"
    private const val CHANNEL_ID = "photo_indexing"
    private const val NOTIFICATION_ID = 1001
  }
}
