package com.example.feinelsora.index

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.feinelsora.data.PhotoIndexDatabase
import com.example.feinelsora.embed.MobileClipModelInfo
import kotlinx.coroutines.Dispatchers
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

  init {
    refresh()
    IndexingScheduler.ensurePeriodicScheduled(appContext)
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
      IndexingScheduler.scheduleOnDemand(appContext)
      IndexingScheduler.ensurePeriodicScheduled(appContext)
    }
  }

  fun startIndexing() {
    refresh()
    if (PhotoPermissions.hasAnyAccess(appContext)) {
      IndexingScheduler.scheduleOnDemand(appContext)
      IndexingScheduler.ensurePeriodicScheduled(appContext)
    }
  }

  fun retry() {
    startIndexing()
  }
}
