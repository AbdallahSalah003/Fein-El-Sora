package com.example.feinelsora.index

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ThumbnailLoader(
  context: Context,
  private val maxDimension: Int = DEFAULT_MAX_DIMENSION,
) {
  private val appContext = context.applicationContext
  private val resolver = appContext.contentResolver

  suspend fun load(photo: ScannedPhoto): Bitmap? =
    withContext(Dispatchers.IO) {
      val uri = Uri.parse(photo.contentUri)
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          return@withContext resolver.loadThumbnail(uri, Size(maxDimension, maxDimension), null)
        } else {
          @Suppress("DEPRECATION")
          val thumbnail =
            MediaStore.Images.Thumbnails.getThumbnail(
              resolver,
              photo.mediaId,
              MediaStore.Images.Thumbnails.MINI_KIND,
              null,
            )
          if (thumbnail != null) return@withContext thumbnail
        }
      } catch (e: Exception) {
        Log.d(LOG_TAG, "Thumbnail API failed for ${photo.contentUri}; decoding instead", e)
      }

      try {
        decodeSampled(uri)
      } catch (e: OutOfMemoryError) {
        Log.w(LOG_TAG, "Out of memory loading thumbnail for ${photo.contentUri}", e)
        null
      } catch (e: Exception) {
        Log.w(LOG_TAG, "Couldn't load thumbnail for ${photo.contentUri}", e)
        null
      }
    }

  private fun decodeSampled(uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    } ?: return null
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val options =
      BitmapFactory.Options().apply {
        inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight)
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    return resolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, options)
    }
  }

  private fun calculateInSampleSize(width: Int, height: Int): Int {
    var sampleSize = 1
    while (
      width / (sampleSize * 2) >= maxDimension && height / (sampleSize * 2) >= maxDimension
    ) {
      sampleSize *= 2
    }
    return sampleSize
  }

  companion object {
    private const val LOG_TAG = "ThumbnailLoader"
    private const val DEFAULT_MAX_DIMENSION = 512
  }
}
