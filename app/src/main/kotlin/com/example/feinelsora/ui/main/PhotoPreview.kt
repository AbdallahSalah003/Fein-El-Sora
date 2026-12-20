package com.example.feinelsora.ui.main

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.example.feinelsora.R
import com.example.feinelsora.data.MockPhoto

@Composable
fun PhotoPreview(photo: MockPhoto, onDismiss: () -> Unit) {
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

    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Color(0xFF0C0F13))
          .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
      Image(
        painter = painterResource(photo.imageRes),
        contentDescription = photo.description,
        contentScale = ContentScale.Fit,
        modifier =
          Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 64.dp, bottom = 96.dp),
      )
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
      Column(
        modifier =
          Modifier.align(Alignment.BottomStart)
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = photo.description,
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
        )
        Text(
          text = photo.date,
          style = MaterialTheme.typography.labelMedium,
          color = Color.White.copy(alpha = 0.65f),
        )
      }
    }
  }
}
