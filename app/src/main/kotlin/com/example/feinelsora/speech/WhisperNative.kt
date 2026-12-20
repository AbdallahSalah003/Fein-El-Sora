package com.example.feinelsora.speech

import android.content.res.AssetManager

object WhisperNative {
  init {
    System.loadLibrary("whisper_jni")
  }

  external fun nativeLoadModel(path: String): Long

  external fun nativeLoadModelFromAsset(assetManager: AssetManager, assetPath: String): Long

  external fun nativeTranscribe(contextHandle: Long, samples: FloatArray, threads: Int): String?

  external fun nativeFree(contextHandle: Long)
}
