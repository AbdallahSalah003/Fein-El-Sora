package com.example.feinelsora.ui.main

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.feinelsora.data.MockPhoto

@Composable
fun PhotoGrid(
  photos: List<MockPhoto>,
  onPhotoClick: (MockPhoto) -> Unit,
  modifier: Modifier = Modifier,
  header: LazyGridScope.() -> Unit = {},
) {
  LazyVerticalGrid(
    columns = GridCells.Adaptive(minSize = 150.dp),
    modifier = modifier,
    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    header()
    items(items = photos, key = { it.id }) { photo ->
      PhotoGridItem(photo = photo, onClick = { onPhotoClick(photo) })
    }
  }
}

@Composable
fun PhotoGridItem(
  photo: MockPhoto,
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
      Image(
        painter = painterResource(photo.imageRes),
        contentDescription = photo.description,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(0x990D1116),
        contentColor = Color.White,
        modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
      ) {
        Text(
          text = photo.date,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
        )
      }
    }
  }
}
