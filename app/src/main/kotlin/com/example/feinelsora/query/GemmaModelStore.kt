package com.example.feinelsora.query

import android.content.Context
import java.io.File
import java.io.IOException

class GemmaModelStore(context: Context) {
  private val appContext = context.applicationContext

  fun findModelAssetName(): String? {
    val assets =
      runCatching { appContext.assets.list(MODELS_DIR)?.toSet() }.getOrNull() ?: return null
    return MODEL_FILE_NAMES.firstOrNull { it in assets }
  }

  fun hasModelAsset(): Boolean = findModelAssetName() != null

  fun ensureModelFile(): File {
    val modelFileName = findModelAssetName() ?: throw QueryModelMissingException()
    val assetPath = "$MODELS_DIR/$modelFileName"
    val target = File(File(appContext.filesDir, MODELS_DIR), modelFileName)
    val assetLength =
      runCatching { appContext.assets.openFd(assetPath).use { it.length } }
        .getOrNull()
        ?.takeIf { it > 0L }
    if (target.isFile && target.length() > 0L && (assetLength == null || target.length() == assetLength)) {
      return target
    }

    target.parentFile?.mkdirs()
    val temp = File(target.parentFile, "$modelFileName.tmp")
    try {
      appContext.assets.open(assetPath).use { input ->
        temp.outputStream().buffered().use { output -> input.copyTo(output) }
      }
      if (target.exists() && !target.delete()) {
        throw IOException("Couldn't replace existing Gemma model file")
      }
      if (!temp.renameTo(target)) {
        temp.copyTo(target, overwrite = true)
        temp.delete()
      }
    } catch (e: Exception) {
      temp.delete()
      throw e
    }
    return target
  }

  companion object {
    const val PREFERRED_MODEL_FILE_NAME = "gemma-3-1b-it-Q4_K_M.gguf"
    const val FALLBACK_MODEL_FILE_NAME = "gemma-3-1b-it-q4_0.gguf"
    private val MODEL_FILE_NAMES =
      listOf(PREFERRED_MODEL_FILE_NAME, FALLBACK_MODEL_FILE_NAME)
    private const val MODELS_DIR = "models"
  }
}
