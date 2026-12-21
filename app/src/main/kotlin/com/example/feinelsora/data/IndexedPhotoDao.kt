package com.example.feinelsora.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

data class IndexedPhotoMetadata(
  @ColumnInfo(name = "volume_name") val volumeName: String,
  @ColumnInfo(name = "media_id") val mediaId: Long,
  @ColumnInfo(name = "content_uri") val contentUri: String,
  @ColumnInfo(name = "date_modified") val dateModified: Long,
  @ColumnInfo(name = "size") val size: Long,
)

data class IndexedPhotoEmbedding(
  @ColumnInfo(name = "volume_name") val volumeName: String,
  @ColumnInfo(name = "media_id") val mediaId: Long,
  @ColumnInfo(name = "content_uri") val contentUri: String,
  @ColumnInfo(name = "date_modified") val dateModified: Long,
  @ColumnInfo(name = "embedding") val embedding: ByteArray,
)

@Dao
abstract class IndexedPhotoDao {
  @Query(
    "SELECT volume_name, media_id, content_uri, date_modified, size " +
      "FROM indexed_photos WHERE model_version = :modelVersion"
  )
  abstract suspend fun getMetadataForModel(modelVersion: String): List<IndexedPhotoMetadata>

  @Query(
    "SELECT volume_name, media_id, content_uri, date_modified, embedding " +
      "FROM indexed_photos WHERE model_version = :modelVersion"
  )
  abstract suspend fun getEmbeddingsForModel(modelVersion: String): List<IndexedPhotoEmbedding>

  @Query(
    "SELECT COUNT(*) FROM indexed_photos WHERE model_version = :modelVersion"
  )
  abstract suspend fun countForModel(modelVersion: String): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  abstract suspend fun insertAll(photos: List<IndexedPhotoEntity>)

  @Transaction
  open suspend fun upsertBatch(photos: List<IndexedPhotoEntity>) {
    if (photos.isEmpty()) return
    insertAll(photos)
  }

  @Query(
    "DELETE FROM indexed_photos WHERE volume_name = :volumeName AND media_id IN (:mediaIds)"
  )
  abstract suspend fun deleteByKeys(volumeName: String, mediaIds: List<Long>)

  @Query("DELETE FROM indexed_photos WHERE model_version != :modelVersion")
  abstract suspend fun deleteOtherModels(modelVersion: String)

  @Query("DELETE FROM indexed_photos")
  abstract suspend fun clear()
}
