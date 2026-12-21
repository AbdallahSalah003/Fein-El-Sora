package com.example.feinelsora.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

@Entity(
  tableName = "indexed_photos",
  primaryKeys = ["volume_name", "media_id"],
  indices = [
    Index(value = ["content_uri"], unique = true),
    Index(value = ["model_version"]),
  ],
)
data class IndexedPhotoEntity(
  @ColumnInfo(name = "volume_name") val volumeName: String,
  @ColumnInfo(name = "media_id") val mediaId: Long,
  @ColumnInfo(name = "content_uri") val contentUri: String,
  @ColumnInfo(name = "embedding") val embedding: ByteArray,
  @ColumnInfo(name = "model_version") val modelVersion: String,
  @ColumnInfo(name = "date_modified") val dateModified: Long,
  @ColumnInfo(name = "size") val size: Long,
  @ColumnInfo(name = "indexed_at") val indexedAt: Long,
)
