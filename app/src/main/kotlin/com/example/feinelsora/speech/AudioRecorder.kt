package com.example.feinelsora.speech

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.IOException
import kotlin.math.max

class AudioRecorder {
  @Volatile private var stopRequested = false

  fun stop() {
    stopRequested = true
  }

  @SuppressLint("MissingPermission")
  fun record(): FloatArray {
    val minBufferBytes =
      AudioRecord.getMinBufferSize(
        SAMPLE_RATE,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
    if (minBufferBytes <= 0) {
      throw IOException("Unable to determine AudioRecord buffer size: $minBufferBytes")
    }

    val bufferSizeBytes = max(minBufferBytes * 2, READ_CHUNK_SAMPLES * 2 * 4)
    val record =
      AudioRecord.Builder()
        .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()
        )
        .setBufferSizeInBytes(bufferSizeBytes)
        .build()

    if (record.state != AudioRecord.STATE_INITIALIZED) {
      record.release()
      throw IOException("AudioRecord could not be initialized")
    }

    val chunks = ArrayList<ShortArray>()
    var totalSamples = 0
    try {
      if (stopRequested) return FloatArray(0)
      record.startRecording()
      if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
        throw IOException("AudioRecord failed to start")
      }
      val readBuffer = ShortArray(READ_CHUNK_SAMPLES)
      while (!stopRequested) {
        val read = record.read(readBuffer, 0, readBuffer.size)
        when {
          read > 0 -> {
            chunks.add(readBuffer.copyOf(read))
            totalSamples += read
          }
          read < 0 -> throw IOException("AudioRecord read failed: $read")
        }
      }
    } finally {
      runCatching { record.stop() }
      record.release()
    }

    val samples = FloatArray(totalSamples)
    var index = 0
    for (chunk in chunks) {
      for (sample in chunk) {
        samples[index++] = sample / 32768f
      }
    }
    chunks.clear()
    return samples
  }

  companion object {
    const val SAMPLE_RATE = 16_000
    private const val READ_CHUNK_SAMPLES = 1_600
  }
}
