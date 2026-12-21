package com.example.feinelsora.embed

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object MobileClipImagePreprocessor {
  private const val INPUT_SIZE = MobileClipModelInfo.IMAGE_INPUT_SIZE
  private const val PLANE_SIZE = INPUT_SIZE * INPUT_SIZE
  private const val INPUT_ELEMENTS = MobileClipModelInfo.IMAGE_CHANNELS * PLANE_SIZE

  fun preprocess(bitmap: Bitmap): FloatArray {
    if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
      throw IllegalArgumentException("Bitmap is unavailable")
    }

    var softwareBitmap = bitmap
    if (bitmap.config != Bitmap.Config.ARGB_8888) {
      softwareBitmap =
        bitmap.copy(Bitmap.Config.ARGB_8888, false)
          ?: throw IllegalStateException("Couldn't convert bitmap to ARGB_8888")
    }

    var resized: Bitmap? = null
    try {
      val width = softwareBitmap.width
      val height = softwareBitmap.height
      val scale = INPUT_SIZE.toFloat() / min(width, height)
      val resizedWidth = max(INPUT_SIZE, (width * scale).roundToInt())
      val resizedHeight = max(INPUT_SIZE, (height * scale).roundToInt())
      resized =
        if (resizedWidth == width && resizedHeight == height) {
          softwareBitmap
        } else {
          Bitmap.createScaledBitmap(softwareBitmap, resizedWidth, resizedHeight, true)
        }

      val cropLeft = Math.rint((resized.width - INPUT_SIZE) / 2.0).toInt()
      val cropTop = Math.rint((resized.height - INPUT_SIZE) / 2.0).toInt()
      val pixels = IntArray(PLANE_SIZE)
      resized.getPixels(pixels, 0, INPUT_SIZE, cropLeft, cropTop, INPUT_SIZE, INPUT_SIZE)

      val output = FloatArray(INPUT_ELEMENTS)
      val greenOffset = PLANE_SIZE
      val blueOffset = PLANE_SIZE * 2
      for (index in pixels.indices) {
        val pixel = pixels[index]
        output[index] = ((pixel shr 16) and 0xFF) / 255f
        output[greenOffset + index] = ((pixel shr 8) and 0xFF) / 255f
        output[blueOffset + index] = (pixel and 0xFF) / 255f
      }
      return output
    } finally {
      if (resized != null && resized !== softwareBitmap && !resized.isRecycled) {
        resized.recycle()
      }
      if (softwareBitmap !== bitmap && !softwareBitmap.isRecycled) {
        softwareBitmap.recycle()
      }
    }
  }
}
