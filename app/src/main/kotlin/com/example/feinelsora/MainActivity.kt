package com.example.feinelsora

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.feinelsora.ui.main.MainScreen
import com.example.feinelsora.ui.theme.FeinElSoraTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      FeinElSoraTheme { MainScreen() }
    }
  }
}
