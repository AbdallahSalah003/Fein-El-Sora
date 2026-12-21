package com.example.feinelsora.embed

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OnnxTensorLike
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.feinelsora.speech.WhisperCpuConfig
import java.nio.FloatBuffer
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

class MobileClipImageEncoder(
  context: Context,
  private val threads: Int = WhisperCpuConfig.preferredThreadCount,
) : MobileClipImageEmbedder {
  private val modelStore = MobileClipModelStore(context)
  private val dispatcher =
    Executors.newSingleThreadExecutor { runnable ->
          Thread(runnable, "mobileclip-image").apply { isDaemon = true }
        }
        .asCoroutineDispatcher()

  @Volatile private var closed = false
  private var environment: OrtEnvironment? = null
  private var session: OrtSession? = null

  override val modelVersion: String
    get() = MobileClipModelInfo.MODEL_VERSION

  override val embeddingDimension: Int
    get() = MobileClipModelInfo.EMBEDDING_DIMENSION

  override suspend fun prepare() =
    withContext(dispatcher) {
      ensureLoaded()
      Unit
    }

  override suspend fun encode(input: Bitmap): FloatArray =
    encodeBatch(listOf(input)).single()

  suspend fun encodeBatch(bitmaps: List<Bitmap>): List<FloatArray> =
    withContext(dispatcher) {
      if (bitmaps.isEmpty()) return@withContext emptyList()
      val inputs = bitmaps.map { bitmap -> MobileClipImagePreprocessor.preprocess(bitmap) }
      encodePreprocessedOnDispatcher(inputs)
    }

  override suspend fun encodePreprocessed(inputs: List<FloatArray>): List<FloatArray> =
    withContext(dispatcher) { encodePreprocessedOnDispatcher(inputs) }

  private fun encodePreprocessedOnDispatcher(inputs: List<FloatArray>): List<FloatArray> {
    if (inputs.isEmpty()) return emptyList()
    ensureLoaded()
    val currentSession = session ?: throw MobileClipModelLoadException()
    val currentEnvironment = environment ?: throw MobileClipModelLoadException()
    val batchSize = inputs.size
    val inputElements = MobileClipModelInfo.IMAGE_CHANNELS * MobileClipModelInfo.IMAGE_INPUT_SIZE * MobileClipModelInfo.IMAGE_INPUT_SIZE
    for (input in inputs) {
      if (input.size != inputElements) {
        throw MobileClipInferenceException(
          "Expected $inputElements image values but got ${input.size}"
        )
      }
    }

    val flatInput = FloatArray(batchSize * inputElements)
    for (index in inputs.indices) {
      System.arraycopy(inputs[index], 0, flatInput, index * inputElements, inputElements)
    }
    val shape =
      longArrayOf(
        batchSize.toLong(),
        MobileClipModelInfo.IMAGE_CHANNELS.toLong(),
        MobileClipModelInfo.IMAGE_INPUT_SIZE.toLong(),
        MobileClipModelInfo.IMAGE_INPUT_SIZE.toLong(),
      )

    try {
      OnnxTensor.createTensor(currentEnvironment, FloatBuffer.wrap(flatInput), shape).use { tensor ->
        currentSession
          .run(mapOf<String, OnnxTensorLike>(MobileClipModelInfo.IMAGE_INPUT_NAME to tensor))
          .use { result ->
            val output = result.get(0) as? OnnxTensor
              ?: throw MobileClipInferenceException("Image encoder returned no tensor")
            val buffer = output.floatBuffer
            val expectedValues = batchSize * MobileClipModelInfo.EMBEDDING_DIMENSION
            if (buffer.remaining() < expectedValues) {
              throw MobileClipInferenceException(
                "Unexpected image embedding size: ${buffer.remaining()}"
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
      throw MobileClipInferenceException("Image encoder inference failed", e)
    }
  }

  private fun ensureLoaded() {
    if (closed) throw MobileClipModelLoadException("Image encoder is closed")
    if (session != null) return
    val startNanos = System.nanoTime()
    val modelFile = modelStore.ensureImageModel()
    val env = MobileClipOrtEnvironment.get()
    val options = OrtSession.SessionOptions()
    try {
      options.setIntraOpNumThreads(threads)
      options.setInterOpNumThreads(1)
      options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
      val created = env.createSession(modelFile.absolutePath, options)
      environment = env
      session = created
      val elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L
      Log.d(LOG_TAG, "Loaded image encoder in ${elapsedMillis}ms threads=$threads")
    } catch (e: MobileClipException) {
      throw e
    } catch (e: Exception) {
      throw MobileClipModelLoadException("Couldn't load MobileCLIP2 image encoder", e)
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
      environment = null
    }
    dispatcher.close()
  }

  companion object {
    private const val LOG_TAG = "MobileClipImageEncoder"
  }
}
