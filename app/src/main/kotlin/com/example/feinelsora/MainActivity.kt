package com.example.feinelsora

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.example.feinelsora.index.IndexingViewModel
import com.example.feinelsora.index.MediaStoreContentObserver
import com.example.feinelsora.ui.main.MainScreen
import com.example.feinelsora.ui.theme.FeinElSoraTheme

class MainActivity : ComponentActivity() {
  private val indexingViewModel: IndexingViewModel by viewModels()
  private lateinit var mediaStoreObserver: MediaStoreContentObserver

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    mediaStoreObserver = MediaStoreContentObserver(this, lifecycleScope)
    enableEdgeToEdge()
    setContent {
      FeinElSoraTheme { MainScreen(indexingViewModel = indexingViewModel) }
    }
  }

  override fun onStart() {
    super.onStart()
    mediaStoreObserver.start()
  }

  override fun onResume() {
    super.onResume()
    indexingViewModel.refresh()
  }

  override fun onStop() {
    mediaStoreObserver.stop()
    super.onStop()
  }
}
