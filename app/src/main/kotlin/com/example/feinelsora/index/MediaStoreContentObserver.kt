package com.example.feinelsora.index

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MediaStoreContentObserver(
  context: Context,
  private val scope: CoroutineScope,
  private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS,
  private val onMediaChanged: () -> Unit = {
    IndexingScheduler.scheduleOnDemand(context.applicationContext)
  },
) {
  private val appContext = context.applicationContext
  private val resolver = appContext.contentResolver
  private val handler = Handler(Looper.getMainLooper())
  private var registered = false
  private var debounceJob: Job? = null

  private val observer =
    object : ContentObserver(handler) {
      override fun onChange(selfChange: Boolean) {
        scheduleOnChange()
      }

      override fun onChange(selfChange: Boolean, uri: Uri?) {
        scheduleOnChange()
      }
    }

  fun start() {
    if (registered) return
    var anyRegistered = false
    try {
      val uris = observedUris()
      for (uri in uris) {
        try {
          resolver.registerContentObserver(uri, true, observer)
          anyRegistered = true
        } catch (e: Exception) {
          Log.w(LOG_TAG, "Couldn't register MediaStore observer for $uri", e)
        }
      }
    } catch (e: Exception) {
      Log.w(LOG_TAG, "Couldn't prepare MediaStore observer", e)
    }
    registered = anyRegistered
  }

  fun stop() {
    if (!registered) {
      debounceJob?.cancel()
      debounceJob = null
      return
    }
    try {
      resolver.unregisterContentObserver(observer)
    } catch (e: Exception) {
      Log.w(LOG_TAG, "Couldn't unregister MediaStore observer", e)
    }
    registered = false
    debounceJob?.cancel()
    debounceJob = null
  }

  private fun scheduleOnChange() {
    if (!PhotoPermissions.hasAnyAccess(appContext)) return
    debounceJob?.cancel()
    debounceJob =
      scope.launch {
        delay(debounceMillis)
        try {
          onMediaChanged()
        } catch (e: Exception) {
          Log.w(LOG_TAG, "Couldn't schedule indexing after media change", e)
        }
      }
  }

  private fun observedUris(): Set<Uri> {
    val uris = LinkedHashSet<Uri>()
    uris.add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val volumes =
        runCatching { MediaStore.getExternalVolumeNames(appContext) }
          .getOrElse {
            Log.w(LOG_TAG, "Couldn't list MediaStore volumes for observer", it)
            emptySet()
          }
      for (volumeName in volumes) {
        uris.add(MediaStore.Images.Media.getContentUri(volumeName))
      }
    }
    return uris
  }

  companion object {
    private const val LOG_TAG = "MediaStoreContentObserver"
    private const val DEFAULT_DEBOUNCE_MILLIS = 1_500L
  }
}
