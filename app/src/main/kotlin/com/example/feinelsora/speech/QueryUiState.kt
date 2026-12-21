package com.example.feinelsora.speech

sealed interface QueryUiState {
  data object Idle : QueryUiState

  data class Parsing(val input: String) : QueryUiState

  data class Parsed(
    val input: String,
    val searchText: String,
    val parseMillis: Long,
    val threadCount: Int,
  ) : QueryUiState

  data class Error(val input: String, val error: QueryError) : QueryUiState
}

enum class QueryError {
  MODEL_MISSING,
  MODEL_LOAD_FAILED,
  INFERENCE_FAILED,
  INVALID_OUTPUT,
  EMPTY_QUERY,
}
