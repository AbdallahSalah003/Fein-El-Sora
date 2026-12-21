package com.example.feinelsora.embed

import android.content.Context
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

class MobileClipModelStore(context: Context) {
  private val appContext = context.applicationContext
  private val modelDir = File(appContext.filesDir, MobileClipModelInfo.MODEL_DIR)

  @Synchronized
  fun ensureImageModel(): File {
    ensureAssetFile(MobileClipModelInfo.VISUAL_DATA_FILE)
    return ensureAssetFile(MobileClipModelInfo.VISUAL_MODEL_FILE)
  }

  @Synchronized
  fun ensureTextModel(): TextModelFiles {
    ensureAssetFile(MobileClipModelInfo.TEXT_DATA_FILE)
    val tokenizerFile = ensureAssetFile(MobileClipModelInfo.TOKENIZER_FILE)
    val modelFile = ensureAssetFile(MobileClipModelInfo.TEXT_MODEL_FILE)
    return TextModelFiles(modelFile = modelFile, tokenizerFile = tokenizerFile)
  }

  private fun ensureAssetFile(fileName: String): File {
    val assetPath = "${MobileClipModelInfo.MODEL_DIR}/$fileName"
    if (!hasAsset(fileName)) {
      throw MobileClipModelMissingException("Missing MobileCLIP2 asset: $assetPath")
    }
    if (!modelDir.exists() && !modelDir.mkdirs()) {
      throw MobileClipModelLoadException("Couldn't create MobileCLIP2 model directory")
    }

    val target = File(modelDir, fileName)
    val expectedLength =
      runCatching { appContext.assets.openFd(assetPath).use { it.length } }
        .getOrNull()
        ?.takeIf { it > 0L }
    if (target.isFile && target.length() > 0L && (expectedLength == null || target.length() == expectedLength)) {
      return target
    }

    val temp = File(modelDir, "$fileName.tmp")
    try {
      appContext.assets.open(assetPath).use { input ->
        temp.outputStream().buffered(COPY_BUFFER_SIZE).use { output ->
          input.copyTo(output, COPY_BUFFER_SIZE)
        }
      }
      if (target.exists() && !target.delete()) {
        throw IOException("Couldn't replace existing MobileCLIP2 file: $fileName")
      }
      if (!temp.renameTo(target)) {
        temp.copyTo(target, overwrite = true)
        temp.delete()
      }
    } catch (e: FileNotFoundException) {
      temp.delete()
      throw MobileClipModelMissingException("Missing MobileCLIP2 asset: $assetPath")
    } catch (e: MobileClipException) {
      temp.delete()
      throw e
    } catch (e: Exception) {
      temp.delete()
      throw MobileClipModelLoadException("Couldn't copy MobileCLIP2 asset: $fileName", e)
    }
    return target
  }

  private fun hasAsset(fileName: String): Boolean =
    runCatching { appContext.assets.list(MobileClipModelInfo.MODEL_DIR)?.contains(fileName) == true }
      .getOrDefault(false)

  data class TextModelFiles(val modelFile: File, val tokenizerFile: File)

  companion object {
    private const val COPY_BUFFER_SIZE = 64 * 1024
  }
}
