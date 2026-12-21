package com.example.feinelsora.data

data class SearchPhoto(
  val volumeName: String,
  val mediaId: Long,
  val contentUri: String,
  val dateModified: Long,
  val score: Float,
)
