package com.example.feinelsora.embed

import ai.onnxruntime.OrtEnvironment
import android.util.Log

internal object MobileClipOrtEnvironment {
  @Volatile private var telemetryDisabled = false

  fun get(): OrtEnvironment {
    val environment = OrtEnvironment.getEnvironment()
    if (!telemetryDisabled) {
      synchronized(this) {
        if (!telemetryDisabled) {
          try {
            environment.setTelemetry(false)
          } catch (e: Exception) {
            Log.w(LOG_TAG, "Couldn't disable ONNX Runtime telemetry", e)
          }
          telemetryDisabled = true
        }
      }
    }
    return environment
  }

  private const val LOG_TAG = "MobileClipOrtEnvironment"
}
