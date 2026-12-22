package com.example.feinelsora.ui.main

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.example.feinelsora.R
import com.example.feinelsora.data.SearchPhoto
import com.example.feinelsora.index.ScannedPhoto
import com.example.feinelsora.index.ThumbnailLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen viewer for the search results. Opens on [initialIndex] and lets
 * the user swipe horizontally between the photos in [photos], in the same
 * order as the results; swiping stops at the first and the last photo.
 */
@Composable
fun PhotoPreview(
  photos: List<SearchPhoto>,
  initialIndex: Int,
  onDismiss: () -> Unit,
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties =
      DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
      ),
  ) {
    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
    DisposableEffect(dialogWindow) {
      val controller = dialogWindow?.let { WindowCompat.getInsetsController(it, it.decorView) }
      val previousLightStatus = controller?.isAppearanceLightStatusBars
      val previousLightNavigation = controller?.isAppearanceLightNavigationBars
      if (controller != null) {
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
      }
      onDispose {
        if (controller != null) {
          if (previousLightStatus != null) {
            controller.isAppearanceLightStatusBars = previousLightStatus
          }
          if (previousLightNavigation != null) {
            controller.isAppearanceLightNavigationBars = previousLightNavigation
          }
        }
      }
    }

    val pagerState =
      rememberPagerState(initialPage = initialIndex.coerceAtLeast(0)) { photos.size }

    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Color(0xFF0C0F13))
          .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
      HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
      ) { page ->
        PhotoPreviewPage(photo = photos[page])
      }
      IconButton(
        onClick = onDismiss,
        modifier =
          Modifier.align(Alignment.TopEnd)
            .padding(16.dp)
            .size(48.dp)
            .background(Color.White.copy(alpha = 0.14f), CircleShape),
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_close),
          contentDescription = stringResource(R.string.close_preview),
          tint = Color.White,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun PhotoPreviewPage(photo: SearchPhoto) {
  val context = LocalContext.current
  val thumbnailLoader = remember { ThumbnailLoader(context) }
  var bitmap by remember(photo.contentUri) { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(photo.contentUri) {
    val scanned =
      ScannedPhoto(
        volumeName = photo.volumeName,
        mediaId = photo.mediaId,
        contentUri = photo.contentUri,
        dateModified = 0L,
        size = 0L,
      )
    val loaded =
      withContext(Dispatchers.IO) {
        loadOriginalPhoto(context, Uri.parse(photo.contentUri)) ?: thumbnailLoader.load(scanned)
      }
    if (loaded != null && (bitmap == null || bitmap!!.isRecycled)) {
      bitmap = loaded
    }
  }
  val imageBitmap = bitmap?.let { if (it.isRecycled) null else it.asImageBitmap() }

  Box(modifier = Modifier.fillMaxSize()) {
    if (imageBitmap != null) {
      Image(
        bitmap = imageBitmap,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier =
          Modifier
            .fillMaxSize()
            .padding(start = 12.dp, end = 12.dp, top = 64.dp, bottom = 96.dp),
      )
    }
    Text(
      text = formatDate(photo.dateModified),
      style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
      color = Color.White.copy(alpha = 0.65f),
      modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp, vertical = 24.dp),
    )
  }
}

private fun formatDate(epochMillis: Long): String =
  if (epochMillis <= 0L) {
    ""
  } else {
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(epochMillis))
  }

private const val PREVIEW_MAX_DIMENSION = 2048

private fun loadOriginalPhoto(context: Context, uri: Uri): Bitmap? {
  val maxDimension = PREVIEW_MAX_DIMENSION
  return try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while (
      bounds.outWidth / (sampleSize * 2) >= maxDimension &&
        bounds.outHeight / (sampleSize * 2) >= maxDimension
    ) {
      sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, options)
    }
  } catch (e: OutOfMemoryError) {
    Log.w("PhotoPreview", "Out of memory loading photo $uri", e)
    null
  } catch (e: Exception) {
    Log.w("PhotoPreview", "Couldn't load photo $uri", e)
    null
  }
}
