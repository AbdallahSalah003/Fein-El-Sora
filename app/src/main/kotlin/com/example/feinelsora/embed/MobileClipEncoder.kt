package com.example.feinelsora.embed

import android.graphics.Bitmap
import java.io.Closeable

interface MobileClipEncoder<in T> : Closeable {
  val modelVersion: String
  val embeddingDimension: Int

  suspend fun prepare()

  suspend fun encode(input: T): FloatArray
}

interface MobileClipImageEmbedder : MobileClipEncoder<Bitmap> {
  suspend fun encodePreprocessed(inputs: List<FloatArray>): List<FloatArray>
}

open class MobileClipException(message: String, cause: Throwable? = null) :
  Exception(message, cause)

class MobileClipModelMissingException(message: String = "MobileCLIP2 model assets are missing") :
  MobileClipException(message)

class MobileClipModelLoadException(message: String = "Failed to load MobileCLIP2 model", cause: Throwable? = null) :
  MobileClipException(message, cause)

class MobileClipInferenceException(message: String = "MobileCLIP2 inference failed", cause: Throwable? = null) :
  MobileClipException(message, cause)

internal fun l2NormalizeEmbedding(values: FloatArray): FloatArray {
  if (values.isEmpty()) {
    throw MobileClipInferenceException("Embedding is empty")
  }
  var sumSquares = 0.0
  for (value in values) {
    if (!value.isFinite()) {
      throw MobileClipInferenceException("Embedding contains non-finite values")
    }
    sumSquares += value.toDouble() * value.toDouble()
  }
  val norm = kotlin.math.sqrt(sumSquares)
  if (!norm.isFinite() || norm <= 1e-12) {
    throw MobileClipInferenceException("Embedding has zero norm")
  }
  val inverseNorm = (1.0 / norm).toFloat()
  return FloatArray(values.size) { index -> values[index] * inverseNorm }
}
