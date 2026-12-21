package com.example.feinelsora.embed

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OnnxTensorLike
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import com.example.feinelsora.speech.WhisperCpuConfig
import java.nio.LongBuffer
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

class MobileClipTextEncoder(
  context: Context,
  private val threads: Int = WhisperCpuConfig.preferredThreadCount,
) : MobileClipEncoder<String> {
  private val modelStore = MobileClipModelStore(context)
  private val dispatcher =
    Executors.newSingleThreadExecutor { runnable ->
          Thread(runnable, "mobileclip-text").apply { isDaemon = true }
        }
        .asCoroutineDispatcher()

  @Volatile private var closed = false
  private var environment: OrtEnvironment? = null
  private var session: OrtSession? = null
  private var tokenizer: MobileClipTokenizer? = null

  override val modelVersion: String
    get() = MobileClipModelInfo.MODEL_VERSION

  override val embeddingDimension: Int
    get() = MobileClipModelInfo.EMBEDDING_DIMENSION

  override suspend fun prepare() =
    withContext(dispatcher) {
      ensureLoaded()
      Unit
    }

  override suspend fun encode(input: String): FloatArray = encodeBatch(listOf(input)).single()

  suspend fun encodeBatch(texts: List<String>): List<FloatArray> =
    withContext(dispatcher) {
      if (texts.isEmpty()) emptyList() else encodeBatchOnDispatcher(texts)
    }

  private fun encodeBatchOnDispatcher(texts: List<String>): List<FloatArray> {
    ensureLoaded()
    val currentSession = session ?: throw MobileClipModelLoadException()
    val currentEnvironment = environment ?: throw MobileClipModelLoadException()
    val currentTokenizer = tokenizer ?: throw MobileClipModelLoadException()
    val batchSize = texts.size
    val contextLength = MobileClipModelInfo.TEXT_CONTEXT_LENGTH
    val flatInput = LongArray(batchSize * contextLength)
    for (index in texts.indices) {
      val ids = currentTokenizer.encode(texts[index])
      System.arraycopy(ids, 0, flatInput, index * contextLength, contextLength)
    }
    val shape = longArrayOf(batchSize.toLong(), contextLength.toLong())
    try {
      OnnxTensor.createTensor(currentEnvironment, LongBuffer.wrap(flatInput), shape).use { tensor ->
        currentSession
          .run(mapOf<String, OnnxTensorLike>(MobileClipModelInfo.TEXT_INPUT_NAME to tensor))
          .use { result ->
            val output = result.get(0) as? OnnxTensor
              ?: throw MobileClipInferenceException("Text encoder returned no tensor")
            val buffer = output.floatBuffer
            val expectedValues = batchSize * MobileClipModelInfo.EMBEDDING_DIMENSION
            if (buffer.remaining() < expectedValues) {
              throw MobileClipInferenceException(
                "Unexpected text embedding size: ${buffer.remaining()}"
              )
            }
            val flatOutput = FloatArray(expectedValues)
            buffer.rewind()
            buffer.get(flatOutput)
            return List(batchSize) { index ->
              val start = index * MobileClipModelInfo.EMBEDDING_DIMENSION
              val embedding =
                flatOutput.copyOfRange(start, start + MobileClipModelInfo.EMBEDDING_DIMENSION)
              l2NormalizeEmbedding(embedding)
            }
          }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: MobileClipException) {
      throw e
    } catch (e: Exception) {
      throw MobileClipInferenceException("Text encoder inference failed", e)
    }
  }

  private fun ensureLoaded() {
    if (closed) throw MobileClipModelLoadException("Text encoder is closed")
    if (session != null) return
    val startNanos = System.nanoTime()
    val files = modelStore.ensureTextModel()
    val env = MobileClipOrtEnvironment.get()
    val options = OrtSession.SessionOptions()
    try {
      options.setIntraOpNumThreads(threads)
      options.setInterOpNumThreads(1)
      options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
      val created = env.createSession(files.modelFile.absolutePath, options)
      val loadedTokenizer =
        try {
          MobileClipTokenizer(files.tokenizerFile)
        } catch (e: Exception) {
          runCatching { created.close() }
          throw e
        }
      environment = env
      session = created
      tokenizer = loadedTokenizer
      val elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L
      Log.d(LOG_TAG, "Loaded text encoder in ${elapsedMillis}ms threads=$threads")
    } catch (e: MobileClipException) {
      throw e
    } catch (e: Exception) {
      throw MobileClipModelLoadException("Couldn't load MobileCLIP2 text encoder", e)
    } finally {
      runCatching { options.close() }
    }
  }

  override fun close() {
    if (closed) return
    closed = true
    dispatcher.executor.execute {
      runCatching { session?.close() }
      session = null
      tokenizer = null
      environment = null
    }
    dispatcher.close()
  }

  companion object {
    private const val LOG_TAG = "MobileClipTextEncoder"
  }
}
