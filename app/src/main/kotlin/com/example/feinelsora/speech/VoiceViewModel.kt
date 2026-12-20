package com.example.feinelsora.speech

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VoiceViewModel(application: Application) : AndroidViewModel(application) {
  private val LOG_TAG = "VoiceViewModel"
  private val modelStore = WhisperModelStore(application)
  private val engine = WhisperEngine(modelStore)
  private val _state = MutableStateFlow<VoiceUiState>(VoiceUiState.Idle)
  val state: StateFlow<VoiceUiState> = _state.asStateFlow()

  private var activeRecorder: AudioRecorder? = null
  private var recordingJob: Job? = null

  fun onPermissionRequested() {
    val current = _state.value
    if (
      current is VoiceUiState.Idle ||
        current is VoiceUiState.Completed ||
        current is VoiceUiState.Error
    ) {
      _state.value = VoiceUiState.RequestingPermission
    }
  }

  fun onPermissionGranted() {
    if (_state.value is VoiceUiState.RequestingPermission) {
      _state.value = VoiceUiState.Idle
    }
    startRecording()
  }

  fun onPermissionDenied() {
    _state.value = VoiceUiState.Error(VoiceError.PERMISSION_DENIED)
  }

  fun startRecording() {
    val current = _state.value
    if (
      current is VoiceUiState.Recording ||
        current is VoiceUiState.RequestingPermission ||
        current is VoiceUiState.PreparingModel ||
        current is VoiceUiState.Transcribing
    ) {
      return
    }

    val recorder = AudioRecorder()
    activeRecorder = recorder
    _state.value = VoiceUiState.Recording
    recordingJob = viewModelScope.launch {
      val result = withContext(Dispatchers.IO) { runCatching { recorder.record() } }
      activeRecorder = null

      if (result.isFailure) {
        val error = result.exceptionOrNull()
        if (error is CancellationException) throw error
        _state.value = VoiceUiState.Error(VoiceError.RECORDING_FAILED)
        return@launch
      }

      val samples = result.getOrNull()
      if (samples == null || samples.isEmpty()) {
        if (_state.value is VoiceUiState.Recording) {
          _state.value = VoiceUiState.Idle
        }
        return@launch
      }

      transcribe(samples)
    }
  }

  private suspend fun transcribe(samples: FloatArray) {
    _state.value = VoiceUiState.PreparingModel
    try {
      val audioMillis = samples.size * 1000L / AudioRecorder.SAMPLE_RATE
      val prepareStart = SystemClock.elapsedRealtime()
      engine.prepare()
      val modelLoadMillis = SystemClock.elapsedRealtime() - prepareStart
      _state.value = VoiceUiState.Transcribing
      val inferenceStart = SystemClock.elapsedRealtime()
      val text = engine.transcribe(samples)
      val inferenceMillis = SystemClock.elapsedRealtime() - inferenceStart
      Log.d(
        LOG_TAG,
        "modelLoad=${modelLoadMillis}ms inference=${inferenceMillis}ms audio=${audioMillis}ms threads=${engine.threadCount}",
      )
      _state.value =
        VoiceUiState.Completed(
          text = text,
          inferenceMillis = inferenceMillis,
          audioMillis = audioMillis,
          modelLoadMillis = modelLoadMillis,
          threadCount = engine.threadCount,
        )
    } catch (e: CancellationException) {
      throw e
    } catch (e: ModelMissingException) {
      _state.value = VoiceUiState.Error(VoiceError.MODEL_MISSING)
    } catch (e: ModelLoadException) {
      _state.value = VoiceUiState.Error(VoiceError.MODEL_LOAD_FAILED)
    } catch (e: Exception) {
      _state.value = VoiceUiState.Error(VoiceError.TRANSCRIPTION_FAILED)
    }
  }

  fun stopRecording() {
    if (_state.value is VoiceUiState.Recording) {
      activeRecorder?.stop()
    }
  }

  override fun onCleared() {
    activeRecorder?.stop()
    recordingJob?.cancel()
    engine.close()
    super.onCleared()
  }
}
