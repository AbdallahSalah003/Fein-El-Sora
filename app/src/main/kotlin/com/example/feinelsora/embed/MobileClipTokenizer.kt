package com.example.feinelsora.embed

import java.io.File
import java.text.Normalizer
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

class MobileClipTokenizer(tokenizerFile: File) {
  private val vocab: HashMap<String, Int>
  private val mergeRanks: HashMap<String, Int>
  private val byteEncoder: CharArray = buildByteEncoder()

  init {
    val root = JSONObject(tokenizerFile.readText(Charsets.UTF_8))
    val model = root.getJSONObject("model")
    val vocabJson = model.getJSONObject("vocab")
    vocab = HashMap(vocabJson.length() * 2)
    val keys = vocabJson.keys()
    while (keys.hasNext()) {
      val key = keys.next()
      vocab[key] = vocabJson.getInt(key)
    }
    val mergesJson = model.getJSONArray("merges")
    mergeRanks = HashMap(mergesJson.length() * 2)
    for (index in 0 until mergesJson.length()) {
      val entry = mergesJson.get(index)
      val pair =
        when (entry) {
          is JSONArray -> entry.getString(0) to entry.getString(1)
          is String -> {
            val parts = entry.split(' ', limit = 2)
            if (parts.size == 2) parts[0] to parts[1] else continue
          }
          else -> continue
        }
      mergeRanks[pairKey(pair.first, pair.second)] = index
    }
  }

  fun encode(text: String): LongArray {
    val normalized = normalize(text)
    val tokenIds = ArrayList<Int>(MAX_CONTENT_TOKENS)
    if (normalized.isNotEmpty()) {
      for (match in TOKEN_PATTERN.findAll(normalized)) {
        val encodedBytes = encodeBytes(match.value)
        for (token in bpe(encodedBytes)) {
          tokenIds.add(token)
          if (tokenIds.size >= MAX_CONTENT_TOKENS) break
        }
        if (tokenIds.size >= MAX_CONTENT_TOKENS) break
      }
    }

    val result = LongArray(CONTEXT_LENGTH)
    var index = 0
    result[index++] = START_OF_TEXT_ID
    for (i in 0 until minOf(tokenIds.size, MAX_CONTENT_TOKENS)) {
      result[index++] = tokenIds[i].toLong()
    }
    if (index < CONTEXT_LENGTH) {
      result[index++] = END_OF_TEXT_ID
    }
    while (index < CONTEXT_LENGTH) {
      result[index++] = PAD_ID
    }
    return result
  }

  private fun normalize(text: String): String {
    val nfc = Normalizer.normalize(text, Normalizer.Form.NFC)
    return WHITESPACE_PATTERN.replace(nfc, " ").trim().lowercase(Locale.ROOT)
  }

  private fun encodeBytes(token: String): String {
    val bytes = token.toByteArray(Charsets.UTF_8)
    val builder = StringBuilder(bytes.size)
    for (byte in bytes) {
      builder.append(byteEncoder[byte.toInt() and 0xFF])
    }
    return builder.toString()
  }

  private fun bpe(encodedBytes: String): List<Int> {
    if (encodedBytes.isEmpty()) return emptyList()
    var word = ArrayList<String>(encodedBytes.length)
    for (index in 0 until encodedBytes.length - 1) {
      word.add(encodedBytes[index].toString())
    }
    word.add(encodedBytes.last().toString() + END_OF_WORD_SUFFIX)

    while (word.size > 1) {
      var bestPairFirst: String? = null
      var bestPairSecond: String? = null
      var bestRank = Int.MAX_VALUE
      for (index in 0 until word.size - 1) {
        val first = word[index]
        val second = word[index + 1]
        val rank = mergeRanks[pairKey(first, second)] ?: continue
        if (rank < bestRank) {
          bestRank = rank
          bestPairFirst = first
          bestPairSecond = second
        }
      }
      if (bestPairFirst == null || bestPairSecond == null) break

      val merged = ArrayList<String>(word.size)
      var index = 0
      while (index < word.size) {
        if (
          index < word.size - 1 &&
            word[index] == bestPairFirst &&
            word[index + 1] == bestPairSecond
        ) {
          merged.add(bestPairFirst + bestPairSecond)
          index += 2
        } else {
          merged.add(word[index])
          index += 1
        }
      }
      if (merged.size == word.size) break
      word = merged
    }

    return word.map { token -> vocab[token] ?: UNKNOWN_TOKEN_ID }
  }

  private fun pairKey(first: String, second: String): String = "$first\u0000$second"

  companion object {
    private const val CONTEXT_LENGTH = MobileClipModelInfo.TEXT_CONTEXT_LENGTH
    private const val MAX_CONTENT_TOKENS = CONTEXT_LENGTH - 2
    private const val START_OF_TEXT_ID = 49406L
    private const val END_OF_TEXT_ID = 49407L
    private const val PAD_ID = 0L
    private const val UNKNOWN_TOKEN_ID = 49407
    private const val END_OF_WORD_SUFFIX = "</w>"

    // Note: no (?U) flag here — it is rejected by the ICU regex engine that
    // java.util.regex delegates to on Android 13+, and the CLIP tokenizer spec
    // requires these alternatives to be greedy anyway.
    private val TOKEN_PATTERN =
      Regex("'s|'t|'re|'ve|'m|'ll|'d|[\\p{L}]+|[\\p{N}]|[^\\s\\p{L}\\p{N}]+")

    private val WHITESPACE_PATTERN = Regex("\\s+")

    private fun buildByteEncoder(): CharArray {
      val byteValues = ArrayList<Int>(256)
      for (byte in 33..126) byteValues.add(byte)
      for (byte in 161..172) byteValues.add(byte)
      for (byte in 174..255) byteValues.add(byte)
      val codePoints = byteValues.toMutableList()
      val present = BooleanArray(256)
      for (byte in byteValues) present[byte] = true
      var extra = 0
      for (byte in 0..255) {
        if (!present[byte]) {
          byteValues.add(byte)
          codePoints.add(256 + extra)
          extra += 1
        }
      }
      val encoder = CharArray(256)
      for (index in byteValues.indices) {
        encoder[byteValues[index]] = codePoints[index].toChar()
      }
      return encoder
    }
  }
}
