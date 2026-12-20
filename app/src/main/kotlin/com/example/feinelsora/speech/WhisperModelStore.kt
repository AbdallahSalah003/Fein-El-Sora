package com.example.feinelsora.speech

import android.content.Context
import android.content.res.AssetManager

class ModelMissingException : Exception("Whisper model asset is missing")

class WhisperModelStore(private val context: Context) {
  val assetManager: AssetManager
    get() = context.assets

  val assetPath: String = "$MODELS_DIR/$MODEL_FILE_NAME"

  fun hasModelAsset(): Boolean =
    runCatching { assetManager.list(MODELS_DIR)?.contains(MODEL_FILE_NAME) == true }
      .getOrDefault(false)

  companion object {
    const val MODEL_FILE_NAME = "ggml-whisper-small-egyptian.bin"
    private const val MODELS_DIR = "models"
  }
}
