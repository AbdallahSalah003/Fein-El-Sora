package com.example.feinelsora.index

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import java.io.IOException

data class ScannedPhoto(
  val volumeName: String,
  val mediaId: Long,
  val contentUri: String,
  val dateModified: Long,
  val size: Long,
)

data class PhotoScanResult(
  val photos: List<ScannedPhoto>,
  val scannedVolumes: Set<String>,
  val failedVolumes: Set<String>,
)

class PhotoScanException(message: String, cause: Throwable? = null) :
  Exception(message, cause)

class MediaStorePhotoScanner(private val context: Context) {
  private val resolver = context.applicationContext.contentResolver

  fun scan(): PhotoScanResult {
    val volumes = externalVolumes()
    val photos = ArrayList<ScannedPhoto>()
    val scannedVolumes = LinkedHashSet<String>()
    val failedVolumes = LinkedHashSet<String>()

    for (volumeName in volumes) {
      try {
        val collectionUri = collectionUri(volumeName)
        queryVolume(volumeName, collectionUri, photos)
        scannedVolumes.add(volumeName)
      } catch (e: Exception) {
        failedVolumes.add(volumeName)
        Log.w(LOG_TAG, "Couldn't scan MediaStore volume $volumeName", e)
      }
    }

    if (volumes.isNotEmpty() && scannedVolumes.isEmpty()) {
      throw PhotoScanException(
        "Couldn't scan any MediaStore volume",
        SecurityException("All MediaStore volume queries failed"),
      )
    }

    return PhotoScanResult(
      photos = photos,
      scannedVolumes = scannedVolumes,
      failedVolumes = failedVolumes,
    )
  }

  private fun externalVolumes(): List<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      try {
        val volumes = MediaStore.getExternalVolumeNames(context.applicationContext)
        if (volumes.isEmpty()) listOf(MediaStore.VOLUME_EXTERNAL_PRIMARY) else volumes.toList()
      } catch (e: Exception) {
        Log.w(LOG_TAG, "Couldn't list MediaStore volumes", e)
        listOf(MediaStore.VOLUME_EXTERNAL_PRIMARY)
      }
    } else {
      listOf(LEGACY_EXTERNAL_VOLUME)
    }

  private fun collectionUri(volumeName: String): Uri =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      MediaStore.Images.Media.getContentUri(volumeName)
    } else {
      MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }

  private fun queryVolume(volumeName: String, collectionUri: Uri, out: MutableList<ScannedPhoto>) {
    val projection =
      arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DATE_MODIFIED,
        MediaStore.Images.Media.SIZE,
        MediaStore.Images.Media.MIME_TYPE,
      )
    val sortOrder =
      "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media._ID} DESC"
    val cursor: Cursor =
      resolver.query(collectionUri, projection, null, null, sortOrder)
        ?: throw IOException("MediaStore query returned null for $volumeName")

    cursor.use {
      val idIndex = it.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
      val dateIndex = it.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
      val sizeIndex = it.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
      val mimeIndex = it.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
      while (it.moveToNext()) {
        val id = it.getLong(idIndex)
        if (id <= 0L) continue
        val mimeType = if (it.isNull(mimeIndex)) null else it.getString(mimeIndex)
        if (!isIndexablePhotoMimeType(mimeType)) continue
        val contentUri = ContentUris.withAppendedId(collectionUri, id).toString()
        out.add(
          ScannedPhoto(
            volumeName = volumeName,
            mediaId = id,
            contentUri = contentUri,
            dateModified = it.getLong(dateIndex),
            size = it.getLong(sizeIndex),
          )
        )
      }
    }
  }

  companion object {
    private const val LOG_TAG = "MediaStorePhotoScanner"
    private const val LEGACY_EXTERNAL_VOLUME = "external"

    private fun isIndexablePhotoMimeType(mimeType: String?): Boolean {
      if (mimeType == null) return true
      return !mimeType.equals("image/svg+xml", ignoreCase = true) &&
        !mimeType.equals("image/x-icon", ignoreCase = true) &&
        !mimeType.equals("image/vnd.microsoft.icon", ignoreCase = true)
    }
  }
}
