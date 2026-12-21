package com.example.feinelsora.speech

sealed interface VoiceUiState {
  data object Idle : VoiceUiState

  data object RequestingPermission : VoiceUiState

  data object Recording : VoiceUiState

  data object PreparingModel : VoiceUiState

  data object Transcribing : VoiceUiState

  data object ParsingQuery : VoiceUiState

  data class Completed(
    val text: String,
    val inferenceMillis: Long,
    val audioMillis: Long,
    val modelLoadMillis: Long,
    val threadCount: Int,
  ) : VoiceUiState

  data class Error(val error: VoiceError) : VoiceUiState
}

enum class VoiceError {
  PERMISSION_DENIED,
  RECORDING_FAILED,
  MODEL_MISSING,
  MODEL_LOAD_FAILED,
  TRANSCRIPTION_FAILED,
}
