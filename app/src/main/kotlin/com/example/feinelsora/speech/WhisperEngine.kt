package com.example.feinelsora.speech

import android.util.Log
import java.io.Closeable
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

class ModelLoadException(cause: Throwable? = null) :
  Exception("Failed to load Whisper model", cause)

class TranscriptionException(cause: Throwable? = null) :
  Exception("Whisper transcription failed", cause)

class WhisperEngine(
  private val modelStore: WhisperModelStore,
  private val threads: Int = WhisperCpuConfig.preferredThreadCount,
) : Closeable {
  private val dispatcher =
    Executors.newSingleThreadExecutor { runnable ->
          Thread(runnable, "whisper-native").apply { isDaemon = true }
        }
        .asCoroutineDispatcher()

  private var contextHandle: Long = 0L

  val threadCount: Int
    get() = threads
  private var closed = false

  suspend fun prepare() {
    withContext(dispatcher) {
      if (closed) throw ModelLoadException()
      if (contextHandle != 0L) return@withContext
      Log.d(LOG_TAG, "Selecting $threads threads")
      if (!modelStore.hasModelAsset()) throw ModelMissingException()
      val handle =
        WhisperNative.nativeLoadModelFromAsset(modelStore.assetManager, modelStore.assetPath)
      if (handle == 0L) {
        throw ModelLoadException()
      }
      contextHandle = handle
    }
  }

  suspend fun transcribe(samples: FloatArray): String {
    return withContext(dispatcher) {
      val handle = contextHandle
      if (closed || handle == 0L) throw ModelLoadException()
      WhisperNative.nativeTranscribe(handle, samples, threads) ?: throw TranscriptionException()
    }
  }

  override fun close() {
    if (closed) return
    closed = true
    dispatcher.executor.execute {
      val handle = contextHandle
      contextHandle = 0L
      if (handle != 0L) {
        WhisperNative.nativeFree(handle)
      }
    }
    dispatcher.close()
  }

  companion object {
    private const val LOG_TAG = "WhisperEngine"
  }
}
