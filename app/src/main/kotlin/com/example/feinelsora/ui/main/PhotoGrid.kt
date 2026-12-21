package com.example.feinelsora.ui.main

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.feinelsora.data.SearchPhoto
import com.example.feinelsora.index.ScannedPhoto
import com.example.feinelsora.index.ThumbnailLoader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PhotoGrid(
  photos: List<SearchPhoto>,
  onPhotoClick: (SearchPhoto) -> Unit,
  modifier: Modifier = Modifier,
  header: LazyGridScope.() -> Unit = {},
  placeholder: (LazyGridScope.() -> Unit)? = null,
) {
  LazyVerticalGrid(
    columns = GridCells.Adaptive(minSize = 150.dp),
    modifier = modifier,
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    header()
    if (photos.isEmpty() && placeholder != null) {
      placeholder()
    }
    items(items = photos, key = { "${it.volumeName}:${it.mediaId}" }) { photo ->
      PhotoGridItem(photo = photo, onClick = { onPhotoClick(photo) })
    }
  }
}

@Composable
fun PhotoGridItem(
  photo: SearchPhoto,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().aspectRatio(0.8f),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    shadowElevation = 2.dp,
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      PhotoThumbnail(photo = photo, modifier = Modifier.fillMaxSize())
      val date = formatDate(photo.dateModified)
      if (date.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = Color(0x990D1116),
          contentColor = Color.White,
          modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
        ) {
          Text(
            text = date,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
          )
        }
      }
    }
  }
}

private fun formatDate(epochMillis: Long): String =
  if (epochMillis <= 0L) {
    ""
  } else {
    SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(epochMillis))
  }

@Composable
private fun PhotoThumbnail(photo: SearchPhoto, modifier: Modifier) {
  val context = LocalContext.current
  val thumbnailLoader = remember { ThumbnailLoader(context) }
  var bitmap by remember(photo.contentUri) { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(photo.contentUri) {
    if (bitmap == null) {
      val scanned =
        ScannedPhoto(
          volumeName = photo.volumeName,
          mediaId = photo.mediaId,
          contentUri = photo.contentUri,
          dateModified = 0L,
          size = 0L,
        )
      bitmap = thumbnailLoader.load(scanned)
    }
  }
  val imageBitmap = bitmap?.let { if (it.isRecycled) null else it.asImageBitmap() }
  if (imageBitmap != null) {
    Image(
      bitmap = imageBitmap,
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = modifier,
    )
  }
}
