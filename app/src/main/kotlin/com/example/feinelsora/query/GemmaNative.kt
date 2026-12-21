package com.example.feinelsora.query

object GemmaNative {
  init {
    System.loadLibrary("llama_jni")
  }

  external fun nativeLoadModel(
    path: String,
    threads: Int,
    contextSize: Int,
    batchSize: Int,
  ): Long

  external fun nativeParse(
    handle: Long,
    roles: Array<String>,
    contents: Array<String>,
    maxTokens: Int,
  ): String?

  external fun nativeFree(handle: Long)
}
