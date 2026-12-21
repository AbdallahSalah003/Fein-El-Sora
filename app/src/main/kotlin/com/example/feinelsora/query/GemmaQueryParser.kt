package com.example.feinelsora.query

import android.content.Context
import android.util.Log
import com.example.feinelsora.speech.WhisperCpuConfig
import java.io.Closeable
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

open class QueryParseException(message: String, cause: Throwable? = null) :
  Exception(message, cause)

class QueryModelMissingException : QueryParseException("Gemma model asset is missing")

class QueryModelLoadException(cause: Throwable? = null) :
  QueryParseException("Failed to load Gemma model", cause)

class QueryInferenceException(cause: Throwable? = null) :
  QueryParseException("Gemma query inference failed", cause)

class QueryValidationException(message: String, cause: Throwable? = null) :
  QueryParseException(message, cause)

class GemmaQueryParser(
  context: Context,
  private val threads: Int = WhisperCpuConfig.preferredThreadCount,
  private val contextSize: Int = DEFAULT_CONTEXT_SIZE,
  private val maxTokens: Int = DEFAULT_MAX_TOKENS,
) : Closeable {
  private val modelStore = GemmaModelStore(context)
  private val dispatcher =
    Executors.newSingleThreadExecutor { runnable ->
          Thread(runnable, "gemma-native").apply { isDaemon = true }
        }
        .asCoroutineDispatcher()

  @Volatile private var closed = false
  private var sessionHandle: Long = 0L

  val threadCount: Int
    get() = threads

  suspend fun loadModel(): Result<Unit> =
    withContext(dispatcher) {
      try {
        ensureLoaded()
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Throwable) {
        Result.failure(e)
      }
    }

  suspend fun parseQuery(query: String): Result<String> =
    withContext(dispatcher) {
      try {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
          throw QueryValidationException("Query is empty")
        }
        ensureLoaded()
        val handle = sessionHandle
        if (closed || handle == 0L) {
          throw QueryModelLoadException()
        }

        val (roles, contents) = buildMessages(trimmed)
        val startNanos = System.nanoTime()
        val rawResponse =
          GemmaNative.nativeParse(handle, roles, contents, maxTokens)
            ?: throw QueryInferenceException()
        val searchText = validateResponse(rawResponse)
        val elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L
        Log.d(
          LOG_TAG,
          "parseMillis=$elapsedMillis threads=$threads query=\"$trimmed\" searchText=\"$searchText\"",
        )
        Result.success(searchText)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Throwable) {
        Result.failure(e)
      }
    }

  override fun close() {
    if (closed) return
    closed = true
    dispatcher.executor.execute {
      val handle = sessionHandle
      sessionHandle = 0L
      if (handle != 0L) {
        GemmaNative.nativeFree(handle)
      }
    }
    dispatcher.close()
  }

  fun release() = close()

  private fun ensureLoaded() {
    if (closed) throw QueryModelLoadException()
    if (sessionHandle != 0L) return

    val startNanos = System.nanoTime()
    val modelFile = modelStore.ensureModelFile()
    val handle =
      GemmaNative.nativeLoadModel(modelFile.absolutePath, threads, contextSize, DEFAULT_BATCH_SIZE)
    if (handle == 0L) {
      throw QueryModelLoadException()
    }
    sessionHandle = handle
    val elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L
    Log.d(
      LOG_TAG,
      "loadMillis=$elapsedMillis threads=$threads contextSize=$contextSize maxTokens=$maxTokens",
    )
  }

  private fun buildMessages(query: String): Pair<Array<String>, Array<String>> {
    val roles = ArrayList<String>(2 + FEW_SHOT_EXAMPLES.size * 2)
    val contents = ArrayList<String>(2 + FEW_SHOT_EXAMPLES.size * 2)
    roles.add("system")
    contents.add(SYSTEM_PROMPT)
    for ((user, assistant) in FEW_SHOT_EXAMPLES) {
      roles.add("user")
      contents.add(user)
      roles.add("assistant")
      contents.add(assistant)
    }
    roles.add("user")
    contents.add(query)
    return roles.toTypedArray() to contents.toTypedArray()
  }

  private fun validateResponse(rawResponse: String): String {
    val jsonText = extractJsonObject(rawResponse.trim())
      ?: throw QueryValidationException("Response is not valid JSON")
    val json =
      try {
        JSONObject(jsonText)
      } catch (e: JSONException) {
        throw QueryValidationException("Response is not valid JSON", e)
      }
    if (json.length() != 1 || !json.has(SEARCH_TEXT_KEY)) {
      throw QueryValidationException("Response must contain exactly one search_text key")
    }
    val value = json.opt(SEARCH_TEXT_KEY)
    if (value !is String) {
      throw QueryValidationException("search_text must be a string")
    }
    val words = value.trim().split(WHITESPACE).filter { it.isNotEmpty() }
    if (words.size !in 1..6) {
      throw QueryValidationException("search_text must contain 1-6 words")
    }
    return words.joinToString(" ")
  }

  private fun extractJsonObject(text: String): String? {
    val start = text.indexOf('{')
    val end = text.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    return text.substring(start, end + 1)
  }

  companion object {
    private const val LOG_TAG = "GemmaQueryParser"
    private const val DEFAULT_CONTEXT_SIZE = 2048
    private const val DEFAULT_MAX_TOKENS = 128
    private const val DEFAULT_BATCH_SIZE = 512
    private const val SEARCH_TEXT_KEY = "search_text"
    private val WHITESPACE = Regex("\\s+")

    private val SYSTEM_PROMPT =
      """
      You convert Arabic photo-search queries into a short English description for an image search engine.

      Output exactly one JSON object and nothing else:
      {"search_text": "<english description>"}

      Rules:

      - search_text must contain 1–6 English words describing only visible content: objects, people, animals, scenes, activities, and colors.
      - Understand Egyptian Arabic, Modern Standard Arabic, and Arabic mixed with English.
      - Translate meaning, not word by word. Preserve English words from the query.
      - Remove request words such as show me, find, photos, pictures, and that I took.
      - Remove time references such as last year, last month, months, years, Ramadan, and yesterday.
      - Remove city and country names. Keep landmarks and scenery.
      - Never invent details that were not mentioned.
      - Return JSON only.

      Vocabulary:
      العربية = car, الجنينة = garden, الكنبة = sofa, الترابيزة = table, الأوضة = room, البحر = sea, الشاطئ = beach, الصحرا = desert, الجبل = mountain, الشارع = street, قطة = cat, كلب = dog, العيال = kids, صحابي = my friends, فرح = wedding, عيد ميلاد = birthday party, الأكل = food, ماتش الكورة = football match, الغروب = sunset, الصيد = fishing, الجامعة = university.
      """
        .trimIndent()

    private val FEW_SHOT_EXAMPLES =
      listOf(
        "هات صور العربية اللي في الشارع" to """{"search_text": "car street"}""",
        "وريني صور القطة بتاعت السنة اللي فاتت" to """{"search_text": "cat"}""",
        "عايز صور فرح صحابي في الجبل" to """{"search_text": "wedding mountain"}""",
        "فين صور الغروب على البحر في الغردقة" to """{"search_text": "sunset sea"}""",
        "show me photos of my friends at the beach last month" to
          """{"search_text": "friends beach"}""",
      )
  }
}
