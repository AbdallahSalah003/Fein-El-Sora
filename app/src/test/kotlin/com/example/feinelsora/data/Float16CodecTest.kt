package com.example.feinelsora.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Float16CodecTest {
  @Test
  fun encodeAndDecode_roundTripsRepresentativeValues() {
    val values =
      floatArrayOf(
        0f,
        -0f,
        1f,
        -1f,
        0.5f,
        -2.5f,
        65504f,
        6.1035156e-5f,
        5.9604645e-8f,
        3.140625f,
      )
    val decoded = Float16Codec.decode(Float16Codec.encode(values))
    assertEquals(values.size, decoded.size)
    for (index in values.indices) {
      val expected = values[index]
      val actual = decoded[index]
      if (expected == 0f) {
        assertEquals(expected.toRawBits(), actual.toRawBits())
      } else {
        val tolerance = maxOf(kotlin.math.abs(expected) * 0.002f, 1e-7f)
        assertEquals("Index $index", expected, actual, tolerance)
      }
    }
  }

  @Test
  fun encode_usesLittleEndianHalfPrecision() {
    assertEquals(0x00, Float16Codec.encode(floatArrayOf(1f))[0].toInt() and 0xFF)
    assertEquals(0x3C, Float16Codec.encode(floatArrayOf(1f))[1].toInt() and 0xFF)
    assertEquals(0x00, Float16Codec.encode(floatArrayOf(-2f))[0].toInt() and 0xFF)
    assertEquals(0xC0, Float16Codec.encode(floatArrayOf(-2f))[1].toInt() and 0xFF)
  }

  @Test
  fun decode_readsLittleEndianBytes() {
    val decoded = Float16Codec.decode(byteArrayOf(0x00, 0x38, 0x00, 0xBC.toByte()))
    assertEquals(0.5f, decoded[0], 0f)
    assertEquals(-1f, decoded[1], 0f)
  }

  @Test
  fun encodeAndDecode_preserveInfinityAndNaN() {
    val values = floatArrayOf(Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN)
    val decoded = Float16Codec.decode(Float16Codec.encode(values))
    assertEquals(Float.POSITIVE_INFINITY, decoded[0], 0f)
    assertEquals(Float.NEGATIVE_INFINITY, decoded[1], 0f)
    assertTrue(decoded[2].isNaN())
  }

  @Test
  fun decode_rejectsOddByteCounts() {
    val error = runCatching { Float16Codec.decode(byteArrayOf(0x00)) }.exceptionOrNull()
    assertTrue(error is IllegalArgumentException)
  }
}
