package com.example.feinelsora.index

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class IndexingPhase {
  IDLE,
  SCANNING,
  INDEXING,
  COMPLETED,
  PAUSED,
  ERROR,
}

enum class IndexingError {
  MODEL_MISSING,
  MODEL_LOAD_FAILED,
  SCAN_FAILED,
  DATABASE_FAILED,
  INDEXING_FAILED,
}

data class IndexingState(
  val phase: IndexingPhase = IndexingPhase.IDLE,
  val indexedCount: Int = 0,
  val totalCount: Int = 0,
  val processedCount: Int = 0,
  val failedCount: Int = 0,
  val pauseReason: PauseReason? = null,
  val error: IndexingError? = null,
)

class IndexingStateStore {
  private val _state = MutableStateFlow(IndexingState())
  val state: StateFlow<IndexingState> = _state.asStateFlow()

  fun update(transform: (IndexingState) -> IndexingState) {
    _state.update(transform)
  }

  fun reset() {
    _state.value = IndexingState()
  }

  companion object {
    @Volatile private var instance: IndexingStateStore? = null

    fun getInstance(): IndexingStateStore =
      instance
        ?: synchronized(this) {
          instance ?: IndexingStateStore().also { instance = it }
        }
  }
}
