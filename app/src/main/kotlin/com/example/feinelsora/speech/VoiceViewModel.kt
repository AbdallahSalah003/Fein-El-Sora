package com.example.feinelsora.speech

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.feinelsora.query.GemmaQueryParser
import com.example.feinelsora.query.QueryInferenceException
import com.example.feinelsora.query.QueryModelLoadException
import com.example.feinelsora.query.QueryModelMissingException
import com.example.feinelsora.query.QueryValidationException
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
  private val queryParser = GemmaQueryParser(application)
  private val _state = MutableStateFlow<VoiceUiState>(VoiceUiState.Idle)
  val state: StateFlow<VoiceUiState> = _state.asStateFlow()
  private val _queryState = MutableStateFlow<QueryUiState>(QueryUiState.Idle)
  val queryState: StateFlow<QueryUiState> = _queryState.asStateFlow()

  private var activeRecorder: AudioRecorder? = null
  private var recordingJob: Job? = null
  private var queryJob: Job? = null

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
        current is VoiceUiState.Transcribing ||
        current is VoiceUiState.ParsingQuery
    ) {
      return
    }

    val recorder = AudioRecorder()
    activeRecorder = recorder
    queryJob?.cancel()
    queryJob = null
    _queryState.value = QueryUiState.Idle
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
      _state.value = VoiceUiState.ParsingQuery
      _queryState.value = QueryUiState.Parsing(text)
      val parseStart = SystemClock.elapsedRealtime()
      val parseResult = queryParser.parseQuery(text)
      val parseMillis = SystemClock.elapsedRealtime() - parseStart
      parseResult.fold(
        onSuccess = { searchText ->
          Log.d(
            LOG_TAG,
            "voice queryInput=\"$text\" searchText=\"$searchText\" parseMillis=$parseMillis threads=${queryParser.threadCount}",
          )
          _queryState.value =
            QueryUiState.Parsed(
              input = text,
              searchText = searchText,
              parseMillis = parseMillis,
              threadCount = queryParser.threadCount,
            )
        },
        onFailure = { error ->
          Log.d(LOG_TAG, "voice queryInput=\"$text\" parse failed: ${error.message}")
          _queryState.value = QueryUiState.Error(text, mapQueryError(error))
        },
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

  fun parseTextQuery(query: String) {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) {
      _queryState.value = QueryUiState.Error(query, QueryError.EMPTY_QUERY)
      return
    }
    queryJob?.cancel()
    queryJob =
      viewModelScope.launch {
        _queryState.value = QueryUiState.Parsing(trimmed)
        val parseStart = SystemClock.elapsedRealtime()
        val parseResult = queryParser.parseQuery(trimmed)
        val parseMillis = SystemClock.elapsedRealtime() - parseStart
        parseResult.fold(
          onSuccess = { searchText ->
            Log.d(
              LOG_TAG,
              "text queryInput=\"$trimmed\" searchText=\"$searchText\" parseMillis=$parseMillis threads=${queryParser.threadCount}",
            )
            _queryState.value =
              QueryUiState.Parsed(
                input = trimmed,
                searchText = searchText,
                parseMillis = parseMillis,
                threadCount = queryParser.threadCount,
              )
          },
          onFailure = { error ->
            Log.d(LOG_TAG, "text queryInput=\"$trimmed\" parse failed: ${error.message}")
            _queryState.value = QueryUiState.Error(trimmed, mapQueryError(error))
          },
        )
      }
  }

  fun clearQueryState() {
    queryJob?.cancel()
    queryJob = null
    _queryState.value = QueryUiState.Idle
  }

  private fun mapQueryError(error: Throwable): QueryError =
    when (error) {
      is QueryModelMissingException -> QueryError.MODEL_MISSING
      is QueryModelLoadException -> QueryError.MODEL_LOAD_FAILED
      is QueryValidationException -> QueryError.INVALID_OUTPUT
      is QueryInferenceException -> QueryError.INFERENCE_FAILED
      else -> QueryError.INFERENCE_FAILED
    }

  override fun onCleared() {
    activeRecorder?.stop()
    recordingJob?.cancel()
    queryJob?.cancel()
    queryParser.release()
    engine.close()
    super.onCleared()
  }
}
