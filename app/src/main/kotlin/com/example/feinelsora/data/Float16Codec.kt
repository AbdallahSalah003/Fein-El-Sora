package com.example.feinelsora.data

object Float16Codec {
  fun encode(values: FloatArray): ByteArray {
    val bytes = ByteArray(values.size * 2)
    for (index in values.indices) {
      val bits = floatToHalf(values[index])
      bytes[index * 2] = (bits and 0xFF).toByte()
      bytes[index * 2 + 1] = ((bits ushr 8) and 0xFF).toByte()
    }
    return bytes
  }

  fun decode(bytes: ByteArray): FloatArray {
    if (bytes.size % 2 != 0) {
      throw IllegalArgumentException("Float16 byte array must have an even length")
    }
    val values = FloatArray(bytes.size / 2)
    for (index in values.indices) {
      val low = bytes[index * 2].toInt() and 0xFF
      val high = bytes[index * 2 + 1].toInt() and 0xFF
      values[index] = halfToFloat(low or (high shl 8))
    }
    return values
  }

  internal fun floatToHalf(value: Float): Int {
    val bits = value.toRawBits()
    val sign = (bits ushr 16) and 0x8000
    val exponent = (bits ushr 23) and 0xFF
    val mantissa = bits and 0x7FFFFF

    if (exponent == 0xFF) {
      return if (mantissa == 0) {
        sign or 0x7C00
      } else {
        sign or 0x7E00
      }
    }

    val unbiasedExponent = exponent - 127
    val halfExponent = unbiasedExponent + 15
    if (halfExponent >= 0x1F) {
      return sign or 0x7C00
    }
    if (halfExponent <= 0) {
      if (halfExponent < -10) {
        return sign
      }
      val shiftedMantissa = mantissa or 0x800000
      val shift = 14 - halfExponent
      var halfMantissa = shiftedMantissa ushr shift
      val remainderMask = (1 shl shift) - 1
      val remainder = shiftedMantissa and remainderMask
      val halfway = 1 shl (shift - 1)
      if (remainder > halfway || (remainder == halfway && (halfMantissa and 1) != 0)) {
        halfMantissa += 1
      }
      return sign or halfMantissa
    }

    var roundedMantissa = mantissa ushr 13
    val remainder = mantissa and 0x1FFF
    if (remainder > 0x1000 || (remainder == 0x1000 && (roundedMantissa and 1) != 0)) {
      roundedMantissa += 1
      if (roundedMantissa == 0x400) {
        roundedMantissa = 0
        return sign or ((halfExponent + 1) shl 10)
      }
    }
    return sign or (halfExponent shl 10) or roundedMantissa
  }

  internal fun halfToFloat(bits: Int): Float {
    val sign = (bits and 0x8000) shl 16
    val exponent = (bits ushr 10) and 0x1F
    val mantissa = bits and 0x3FF
    return when {
      exponent == 0 -> {
        if (mantissa == 0) {
          Float.fromBits(sign)
        } else {
          var currentExponent = -14
          var currentMantissa = mantissa
          while ((currentMantissa and 0x400) == 0) {
            currentMantissa = currentMantissa shl 1
            currentExponent -= 1
          }
          currentMantissa = currentMantissa and 0x3FF
          Float.fromBits(
            sign or ((currentExponent + 127) shl 23) or (currentMantissa shl 13)
          )
        }
      }
      exponent == 0x1F -> Float.fromBits(sign or 0x7F800000 or (mantissa shl 13))
      else -> Float.fromBits(sign or ((exponent - 15 + 127) shl 23) or (mantissa shl 13))
    }
  }
}
