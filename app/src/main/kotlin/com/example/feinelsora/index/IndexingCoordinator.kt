package com.example.feinelsora.index

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.example.feinelsora.data.Float16Codec
import com.example.feinelsora.data.IndexedPhotoDao
import com.example.feinelsora.data.IndexedPhotoEntity
import com.example.feinelsora.data.IndexedPhotoMetadata
import com.example.feinelsora.data.PhotoIndexDatabase
import com.example.feinelsora.embed.MobileClipImageEmbedder
import com.example.feinelsora.embed.MobileClipImageEncoder
import com.example.feinelsora.embed.MobileClipImagePreprocessor
import com.example.feinelsora.embed.MobileClipInferenceException
import com.example.feinelsora.embed.MobileClipModelInfo
import com.example.feinelsora.embed.MobileClipModelLoadException
import com.example.feinelsora.embed.MobileClipModelMissingException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface IndexingOutcome {
  data class Completed(
    val indexedCount: Int,
    val totalCount: Int,
    val failedCount: Int,
  ) : IndexingOutcome

  data class Paused(
    val reason: PauseReason,
    val indexedCount: Int,
    val totalCount: Int,
  ) : IndexingOutcome

  data object PermissionMissing : IndexingOutcome

  data class Failed(val error: IndexingError, val cause: Throwable? = null) : IndexingOutcome
}

class IndexingCoordinator(
  context: Context,
  private val dao: IndexedPhotoDao = PhotoIndexDatabase.getInstance(context).indexedPhotoDao(),
  private val scanner: MediaStorePhotoScanner = MediaStorePhotoScanner(context),
  private val thumbnailLoader: ThumbnailLoader = ThumbnailLoader(context),
  private val deviceConditions: DeviceConditions = DeviceConditions(context),
  private val stateStore: IndexingStateStore = IndexingStateStore.getInstance(),
  private val encoderFactory: () -> MobileClipImageEmbedder = { MobileClipImageEncoder(context) },
  private val clock: () -> Long = { System.currentTimeMillis() },
  private val batchSize: Int = chooseBatchSize(context),
) {
  private val appContext = context.applicationContext

  suspend fun run(onProgress: suspend (IndexingState) -> Unit = {}): IndexingOutcome =
    mutex.withLock { runInternal(onProgress) }

  private suspend fun runInternal(onProgress: suspend (IndexingState) -> Unit): IndexingOutcome {
    if (PhotoPermissions.access(appContext) == PhotoAccess.NONE) {
      return permissionMissing(onProgress)
    }

    var encoder: MobileClipImageEmbedder? = null
    try {
      val modelVersion = MobileClipModelInfo.MODEL_VERSION
      val initialStoredCount =
        try {
          dao.countForModel(modelVersion)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(LOG_TAG, "Couldn't count indexed photos", e)
          return fail(IndexingError.DATABASE_FAILED, e, onProgress)
        }

      updateState(
        {
          IndexingState(
            phase = IndexingPhase.SCANNING,
            indexedCount = initialStoredCount,
            totalCount = 0,
            processedCount = 0,
            failedCount = 0,
          )
        },
        onProgress,
      )

      val beforeScanCondition = deviceConditions.check()
      if (!beforeScanCondition.canProceed) {
        return pause(
          reason = beforeScanCondition.pauseReason ?: PauseReason.THERMAL,
          indexedCount = initialStoredCount,
          totalCount = 0,
          processedCount = 0,
          failedCount = 0,
          onProgress = onProgress,
        )
      }

      val scanResult =
        try {
          withContext(Dispatchers.IO) { scanner.scan() }
        } catch (e: CancellationException) {
          throw e
        } catch (e: PhotoScanException) {
          if (PhotoPermissions.access(appContext) == PhotoAccess.NONE) {
            return permissionMissing(onProgress)
          }
          Log.e(LOG_TAG, "MediaStore scan failed", e)
          return fail(IndexingError.SCAN_FAILED, e, onProgress)
        } catch (e: Exception) {
          Log.e(LOG_TAG, "MediaStore scan failed", e)
          return fail(IndexingError.SCAN_FAILED, e, onProgress)
        }

      val access = PhotoPermissions.access(appContext)
      if (access == PhotoAccess.NONE) {
        return permissionMissing(onProgress)
      }

      val existingMetadata =
        try {
          dao.getMetadataForModel(modelVersion)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(LOG_TAG, "Couldn't read indexed photo metadata", e)
          return fail(IndexingError.DATABASE_FAILED, e, onProgress)
        }

      val existingByKey = HashMap<PhotoKey, IndexedPhotoMetadata>(existingMetadata.size * 2)
      for (metadata in existingMetadata) {
        existingByKey[PhotoKey(metadata.volumeName, metadata.mediaId)] = metadata
      }
      val scannedKeys = HashSet<PhotoKey>(scanResult.photos.size * 2)
      for (photo in scanResult.photos) {
        scannedKeys.add(PhotoKey(photo.volumeName, photo.mediaId))
      }

      if (access == PhotoAccess.FULL) {
        val staleByVolume =
          existingMetadata
            .asSequence()
            .filter { metadata ->
              metadata.volumeName in scanResult.scannedVolumes &&
                PhotoKey(metadata.volumeName, metadata.mediaId) !in scannedKeys
            }
            .groupBy { it.volumeName }
        for ((volumeName, stalePhotos) in staleByVolume) {
          try {
            dao.deleteByKeys(volumeName, stalePhotos.map { it.mediaId })
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            Log.e(LOG_TAG, "Couldn't remove stale photos for $volumeName", e)
            return fail(IndexingError.DATABASE_FAILED, e, onProgress)
          }
        }
      }

      try {
        dao.deleteOtherModels(modelVersion)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Couldn't remove embeddings from old model versions", e)
        return fail(IndexingError.DATABASE_FAILED, e, onProgress)
      }

      val pending =
        scanResult.photos.filter { photo ->
          val existing = existingByKey[PhotoKey(photo.volumeName, photo.mediaId)]
          existing == null ||
            existing.dateModified != photo.dateModified ||
            existing.size != photo.size ||
            existing.contentUri != photo.contentUri
        }
      val totalCount = scanResult.photos.size
      val alreadyIndexed = totalCount - pending.size
      val storedAfterReconcile =
        try {
          dao.countForModel(modelVersion)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(LOG_TAG, "Couldn't count indexed photos after reconciliation", e)
          return fail(IndexingError.DATABASE_FAILED, e, onProgress)
        }

      updateState(
        {
          IndexingState(
            phase = IndexingPhase.INDEXING,
            indexedCount = storedAfterReconcile,
            totalCount = totalCount,
            processedCount = alreadyIndexed,
            failedCount = 0,
          )
        },
        onProgress,
      )

      if (pending.isEmpty()) {
        updateState(
          {
            it.copy(
              phase = IndexingPhase.COMPLETED,
              indexedCount = storedAfterReconcile,
              totalCount = totalCount,
              processedCount = totalCount,
              failedCount = 0,
              pauseReason = null,
              error = null,
            )
          },
          onProgress,
        )
        return IndexingOutcome.Completed(storedAfterReconcile, totalCount, 0)
      }

      if (PhotoPermissions.access(appContext) == PhotoAccess.NONE) {
        return permissionMissing(onProgress)
      }
      val beforeModelCondition = deviceConditions.check()
      if (!beforeModelCondition.canProceed) {
        return pause(
          reason = beforeModelCondition.pauseReason ?: PauseReason.THERMAL,
          indexedCount = storedAfterReconcile,
          totalCount = totalCount,
          processedCount = alreadyIndexed,
          failedCount = 0,
          onProgress = onProgress,
        )
      }

      encoder = encoderFactory()
      try {
        encoder.prepare()
      } catch (e: CancellationException) {
        throw e
      } catch (e: MobileClipModelMissingException) {
        Log.e(LOG_TAG, "MobileCLIP2 model is missing", e)
        return fail(IndexingError.MODEL_MISSING, e, onProgress)
      } catch (e: MobileClipModelLoadException) {
        Log.e(LOG_TAG, "Couldn't load MobileCLIP2 model", e)
        return fail(IndexingError.MODEL_LOAD_FAILED, e, onProgress)
      } catch (e: Exception) {
        Log.e(LOG_TAG, "Couldn't prepare MobileCLIP2 model", e)
        return fail(IndexingError.MODEL_LOAD_FAILED, e, onProgress)
      }

      var nextIndex = 0
      var processedCount = alreadyIndexed
      var failedCount = 0
      var storedCount = storedAfterReconcile

      while (nextIndex < pending.size) {
        currentCoroutineContext().ensureActive()
        if (PhotoPermissions.access(appContext) == PhotoAccess.NONE) {
          return permissionMissing(onProgress)
        }
        val condition = deviceConditions.check()
        if (!condition.canProceed) {
          return pause(
            reason = condition.pauseReason ?: PauseReason.THERMAL,
            indexedCount = storedCount,
            totalCount = totalCount,
            processedCount = processedCount,
            failedCount = failedCount,
            onProgress = onProgress,
          )
        }

        val endIndex = minOf(nextIndex + batchSize, pending.size)
        val batch = pending.subList(nextIndex, endIndex)
        val prepared = prepareBatch(batch)
        val unreadableCount = batch.size - prepared.size
        val encoded = encodeBatchWithFallback(encoder, prepared)
        val encodingFailedCount = prepared.size - encoded.size

        val indexedAt = clock()
        val entities = ArrayList<IndexedPhotoEntity>(encoded.size)
        for ((photo, embedding) in encoded) {
          try {
            if (embedding.size != MobileClipModelInfo.EMBEDDING_DIMENSION) {
              throw MobileClipInferenceException(
                "Unexpected embedding dimension ${embedding.size}"
              )
            }
            entities.add(
              IndexedPhotoEntity(
                volumeName = photo.volumeName,
                mediaId = photo.mediaId,
                contentUri = photo.contentUri,
                embedding = Float16Codec.encode(embedding),
                modelVersion = modelVersion,
                dateModified = photo.dateModified,
                size = photo.size,
                indexedAt = indexedAt,
              )
            )
          } catch (e: Exception) {
            Log.w(LOG_TAG, "Couldn't prepare embedding for ${photo.contentUri}", e)
          }
        }
        val entityFailedCount = encoded.size - entities.size

        if (entities.isNotEmpty()) {
          try {
            dao.upsertBatch(entities)
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            Log.e(LOG_TAG, "Couldn't store indexed photos", e)
            return fail(IndexingError.DATABASE_FAILED, e, onProgress)
          }
        }

        storedCount =
          try {
            dao.countForModel(modelVersion)
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            Log.e(LOG_TAG, "Couldn't count indexed photos", e)
            return fail(IndexingError.DATABASE_FAILED, e, onProgress)
          }
        processedCount += batch.size
        failedCount += unreadableCount + encodingFailedCount + entityFailedCount

        updateState(
          {
            it.copy(
              phase = IndexingPhase.INDEXING,
              indexedCount = storedCount,
              totalCount = totalCount,
              processedCount = processedCount,
              failedCount = failedCount,
              pauseReason = null,
              error = null,
            )
          },
          onProgress,
        )
        nextIndex = endIndex
      }

      updateState(
        {
          it.copy(
            phase = IndexingPhase.COMPLETED,
            indexedCount = storedCount,
            totalCount = totalCount,
            processedCount = totalCount,
            failedCount = failedCount,
            pauseReason = null,
            error = null,
          )
        },
        onProgress,
      )
      return IndexingOutcome.Completed(storedCount, totalCount, failedCount)
    } catch (e: CancellationException) {
      throw e
    } catch (e: MobileClipModelMissingException) {
      Log.e(LOG_TAG, "MobileCLIP2 model is missing", e)
      return fail(IndexingError.MODEL_MISSING, e, onProgress)
    } catch (e: MobileClipModelLoadException) {
      Log.e(LOG_TAG, "Couldn't load MobileCLIP2 model", e)
      return fail(IndexingError.MODEL_LOAD_FAILED, e, onProgress)
    } catch (e: Exception) {
      Log.e(LOG_TAG, "Photo indexing failed", e)
      return fail(IndexingError.INDEXING_FAILED, e, onProgress)
    } finally {
      runCatching { encoder?.close() }
    }
  }

  private suspend fun prepareBatch(batch: List<ScannedPhoto>): List<PreparedPhoto> {
    val prepared = ArrayList<PreparedPhoto>(batch.size)
    for (photo in batch) {
      currentCoroutineContext().ensureActive()
      val bitmap = thumbnailLoader.load(photo)
      if (bitmap == null) {
        Log.w(LOG_TAG, "Skipping unreadable photo ${photo.contentUri}")
        continue
      }
      try {
        prepared.add(PreparedPhoto(photo, MobileClipImagePreprocessor.preprocess(bitmap)))
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(LOG_TAG, "Couldn't preprocess photo ${photo.contentUri}", e)
      } finally {
        if (!bitmap.isRecycled) bitmap.recycle()
      }
    }
    return prepared
  }

  private suspend fun encodeBatchWithFallback(
    encoder: MobileClipImageEmbedder,
    prepared: List<PreparedPhoto>,
  ): List<Pair<ScannedPhoto, FloatArray>> {
    if (prepared.isEmpty()) return emptyList()
    return try {
      val embeddings = encoder.encodePreprocessed(prepared.map { it.input })
      if (embeddings.size != prepared.size) {
        throw MobileClipInferenceException(
          "Batch returned ${embeddings.size} embeddings for ${prepared.size} photos"
        )
      }
      prepared.indices.map { index -> prepared[index].photo to embeddings[index] }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(LOG_TAG, "Batch image encoding failed; retrying photos individually", e)
      val results = ArrayList<Pair<ScannedPhoto, FloatArray>>(prepared.size)
      for (item in prepared) {
        currentCoroutineContext().ensureActive()
        try {
          val embedding = encoder.encodePreprocessed(listOf(item.input)).single()
          results.add(item.photo to embedding)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(LOG_TAG, "Couldn't encode photo ${item.photo.contentUri}", e)
        }
      }
      results
    }
  }

  private suspend fun pause(
    reason: PauseReason,
    indexedCount: Int,
    totalCount: Int,
    processedCount: Int,
    failedCount: Int,
    onProgress: suspend (IndexingState) -> Unit,
  ): IndexingOutcome.Paused {
    updateState(
      {
        it.copy(
          phase = IndexingPhase.PAUSED,
          indexedCount = indexedCount,
          totalCount = totalCount,
          processedCount = processedCount,
          failedCount = failedCount,
          pauseReason = reason,
          error = null,
        )
      },
      onProgress,
    )
    return IndexingOutcome.Paused(reason, indexedCount, totalCount)
  }

  private suspend fun permissionMissing(
    onProgress: suspend (IndexingState) -> Unit,
  ): IndexingOutcome.PermissionMissing {
    updateState(
      {
        it.copy(
          phase = IndexingPhase.IDLE,
          pauseReason = null,
          error = null,
        )
      },
      onProgress,
    )
    return IndexingOutcome.PermissionMissing
  }

  private suspend fun fail(
    error: IndexingError,
    cause: Throwable?,
    onProgress: suspend (IndexingState) -> Unit,
  ): IndexingOutcome.Failed {
    updateState(
      {
        it.copy(
          phase = IndexingPhase.ERROR,
          error = error,
          pauseReason = null,
        )
      },
      onProgress,
    )
    return IndexingOutcome.Failed(error, cause)
  }

  private suspend fun updateState(
    transform: (IndexingState) -> IndexingState,
    onProgress: suspend (IndexingState) -> Unit,
  ) {
    stateStore.update(transform)
    val state = stateStore.state.value
    try {
      onProgress(state)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(LOG_TAG, "Indexing progress callback failed", e)
    }
  }

  private data class PhotoKey(val volumeName: String, val mediaId: Long)

  private data class PreparedPhoto(val photo: ScannedPhoto, val input: FloatArray)

  companion object {
    private const val LOG_TAG = "IndexingCoordinator"
    private const val DEFAULT_BATCH_SIZE = 16
    private const val LOW_RAM_BATCH_SIZE = 4
    private const val MEDIUM_RAM_BATCH_SIZE = 8
    private const val MEDIUM_RAM_THRESHOLD_MB = 192

    private val mutex = Mutex()

    private fun chooseBatchSize(context: Context): Int {
      val activityManager =
        context.applicationContext.getSystemService(ActivityManager::class.java)
          ?: return DEFAULT_BATCH_SIZE
      return when {
        activityManager.isLowRamDevice -> LOW_RAM_BATCH_SIZE
        activityManager.memoryClass < MEDIUM_RAM_THRESHOLD_MB -> MEDIUM_RAM_BATCH_SIZE
        else -> DEFAULT_BATCH_SIZE
      }
    }
  }
}
