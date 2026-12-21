package com.example.feinelsora.data

import android.content.Context
import android.util.Log
import com.example.feinelsora.embed.MobileClipModelInfo
import com.example.feinelsora.embed.MobileClipTextEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PhotoSearchRepository(context: Context) {
  private val appContext = context.applicationContext
  private val dao = PhotoIndexDatabase.getInstance(appContext).indexedPhotoDao()
  private val encoder = MobileClipTextEncoder(appContext)

  /**
   * Encodes [searchText] with the MobileCLIP2 text encoder and ranks the stored image
   * embeddings against it with a brute-force dot-product scan. Returns the top [limit]
   * matches sorted by descending similarity. Returns an empty list when there is nothing
   * indexed or the search fails; it never throws for ordinary inference errors.
   */
  suspend fun search(searchText: String, limit: Int = DEFAULT_RESULT_LIMIT): List<SearchPhoto> =
    withContext(Dispatchers.IO) {
      try {
        val queryEmbedding = encoder.encode(searchText.trim())
        scorePhotos(queryEmbedding, limit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Throwable) {
        // Deliberately broad: an unexpected Error (e.g. a model or tokenizer
        // initialization failure) must degrade to empty results, never crash
        // the coroutine or the app.
        Log.e(LOG_TAG, "Photo search failed", e)
        emptyList()
      }
    }

  private suspend fun scorePhotos(queryEmbedding: FloatArray, limit: Int): List<SearchPhoto> {
    if (queryEmbedding.isEmpty()) return emptyList()
    val storedPhotos =
      try {
        dao.getEmbeddingsForModel(MobileClipModelInfo.MODEL_VERSION)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Couldn't read indexed photo embeddings", e)
        return emptyList()
      }
    if (storedPhotos.isEmpty()) return emptyList()

    val scores = FloatArray(storedPhotos.size)
    for (index in storedPhotos.indices) {
      val imageEmbedding = decodeImageEmbedding(storedPhotos[index].embedding)
      var score = 0f
      val size = minOf(imageEmbedding.size, queryEmbedding.size)
      for (dimension in 0 until size) {
        score += imageEmbedding[dimension] * queryEmbedding[dimension]
      }
      scores[index] = score
    }
    return (0 until storedPhotos.size)
      .asSequence()
      .sortedByDescending { index -> scores[index] }
      .take(limit)
      .map { index ->
        val photo = storedPhotos[index]
        SearchPhoto(
          volumeName = photo.volumeName,
          mediaId = photo.mediaId,
          contentUri = photo.contentUri,
          dateModified = photo.dateModified * 1000L,
          score = scores[index],
        )
      }
      .toList()
  }

  private fun decodeImageEmbedding(embedding: ByteArray): FloatArray =
    try {
      Float16Codec.decode(embedding)
    } catch (e: Exception) {
      Log.w(LOG_TAG, "Couldn't decode stored photo embedding", e)
      FloatArray(0)
    }

  fun close() {
    encoder.close()
  }

  companion object {
    private const val LOG_TAG = "PhotoSearchRepository"
    private const val DEFAULT_RESULT_LIMIT = 50
  }
}
