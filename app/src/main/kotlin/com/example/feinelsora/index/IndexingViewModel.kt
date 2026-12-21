package com.example.feinelsora.index

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.feinelsora.data.PhotoIndexDatabase
import com.example.feinelsora.embed.MobileClipModelInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class IndexingViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext = application.applicationContext
  private val dao = PhotoIndexDatabase.getInstance(appContext).indexedPhotoDao()
  private val stateStore = IndexingStateStore.getInstance()

  val state: StateFlow<IndexingState> = stateStore.state

  private val _photoAccess = MutableStateFlow(PhotoPermissions.access(appContext))
  val photoAccess: StateFlow<PhotoAccess> = _photoAccess.asStateFlow()

  private var autoCheckJob: Job? = null

  init {
    refresh()
    IndexingScheduler.ensurePeriodicScheduled(appContext)
    autoCheck()
  }

  fun refresh() {
    _photoAccess.value = PhotoPermissions.access(appContext)
    viewModelScope.launch {
      val storedCount =
        withContext(Dispatchers.IO) {
          runCatching { dao.countForModel(MobileClipModelInfo.MODEL_VERSION) }.getOrNull()
        } ?: return@launch
      stateStore.update { state ->
        when (state.phase) {
          IndexingPhase.IDLE,
          IndexingPhase.COMPLETED,
          IndexingPhase.PAUSED,
          IndexingPhase.ERROR -> state.copy(indexedCount = storedCount)
          IndexingPhase.SCANNING,
          IndexingPhase.INDEXING -> state
        }
      }
    }
  }

  fun onPermissionResult() {
    refresh()
    if (PhotoPermissions.hasAnyAccess(appContext)) {
      autoCheck()
      IndexingScheduler.ensurePeriodicScheduled(appContext)
    }
  }

  /** True while a launch check (possibly mid auto-retry) is still running. */
  fun isAutoCheckActive(): Boolean = autoCheckJob?.isActive == true

  /**
   * Automatically checks for new or deleted photos the moment the screen
   * owns this view model. The check runs in this process (not through
   * WorkManager) so the UI can observe it directly: newly imported photos are
   * indexed and photos deleted from the system are removed from the index.
   * Search stays disabled until the check + any work it triggers completes.
   * A check paused for thermal / low-battery reasons is retried until it
   * finishes, so search is only ever enabled on a real terminal state.
   */
  fun autoCheck() {
    if (autoCheckJob?.isActive == true) return
    if (!PhotoPermissions.hasAnyAccess(appContext)) return
    autoCheckJob =
      viewModelScope.launch {
        val coordinator = IndexingCoordinator(getApplication())
        while (true) {
          val outcome = try {
            coordinator.run()
          } catch (e: CancellationException) {
            throw e
          } catch (e: Throwable) {
            Log.e("IndexingViewModel", "Auto photo check failed", e)
            IndexingOutcome.Failed(IndexingError.INDEXING_FAILED, e)
          }
          when (outcome) {
            is IndexingOutcome.Completed,
            IndexingOutcome.PermissionMissing -> return@launch
            is IndexingOutcome.Failed -> {
              stateStore.update { it.copy(phase = IndexingPhase.ERROR, error = outcome.error) }
              return@launch
            }
            is IndexingOutcome.Paused -> {
              Log.i(
                "IndexingViewModel",
                "Auto photo check paused (${outcome.reason}); retrying in 30s",
              )
              delay(AUTO_CHECK_RETRY_DELAY_MILLIS)
            }
          }
        }
      }
  }

  /** Retry entry point for the retry button when the check ended in error. */
  fun retryAutoCheck() {
    autoCheckJob?.cancel()
    autoCheckJob = null
    refresh()
    autoCheck()
  }

  companion object {
    private const val AUTO_CHECK_RETRY_DELAY_MILLIS = 30_000L
  }
}
