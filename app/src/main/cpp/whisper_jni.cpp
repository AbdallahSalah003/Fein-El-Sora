#include <jni.h>

#include <android/asset_manager.h>
#include <android/asset_manager_jni.h>
#include <android/log.h>

#include <string>

#include "whisper.h"

namespace {

constexpr const char* kLogTag = "WhisperJNI";

void android_log_callback(ggml_log_level level, const char* text, void* /* user_data */) {
  int priority = ANDROID_LOG_INFO;
  if (level == GGML_LOG_LEVEL_ERROR) {
    priority = ANDROID_LOG_ERROR;
  } else if (level == GGML_LOG_LEVEL_WARN) {
    priority = ANDROID_LOG_WARN;
  } else if (level == GGML_LOG_LEVEL_DEBUG) {
    priority = ANDROID_LOG_DEBUG;
  }
  __android_log_write(priority, kLogTag, text);
}

std::string trim(const std::string& text) {
  const char* whitespace = " \t\r\n";
  const auto start = text.find_first_not_of(whitespace);
  if (start == std::string::npos) {
    return {};
  }
  const auto end = text.find_last_not_of(whitespace);
  return text.substr(start, end - start + 1);
}

size_t asset_read(void* context, void* output, size_t read_size) {
  return AAsset_read(static_cast<AAsset*>(context), output, read_size);
}

bool asset_eof(void* context) {
  return AAsset_getRemainingLength64(static_cast<AAsset*>(context)) <= 0;
}

void asset_close(void* context) {
  AAsset_close(static_cast<AAsset*>(context));
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_feinelsora_speech_WhisperNative_nativeLoadModel(
    JNIEnv* env, jobject /* thiz */, jstring model_path) {
  if (model_path == nullptr) {
    return 0;
  }

  const char* chars = env->GetStringUTFChars(model_path, nullptr);
  if (chars == nullptr) {
    return 0;
  }
  const std::string path(chars);
  env->ReleaseStringUTFChars(model_path, chars);

  whisper_log_set(android_log_callback, nullptr);

  whisper_context_params context_params = whisper_context_default_params();
  context_params.use_gpu = false;

  whisper_context* context = whisper_init_from_file_with_params(path.c_str(), context_params);
  if (context == nullptr) {
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to load model from %s", path.c_str());
    return 0;
  }
  return reinterpret_cast<jlong>(context);
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_feinelsora_speech_WhisperNative_nativeLoadModelFromAsset(
    JNIEnv* env, jobject /* thiz */, jobject asset_manager, jstring asset_path) {
  if (asset_manager == nullptr || asset_path == nullptr) {
    return 0;
  }

  AAssetManager* manager = AAssetManager_fromJava(env, asset_manager);
  if (manager == nullptr) {
    return 0;
  }

  const char* chars = env->GetStringUTFChars(asset_path, nullptr);
  if (chars == nullptr) {
    return 0;
  }
  AAsset* asset = AAssetManager_open(manager, chars, AASSET_MODE_STREAMING);
  env->ReleaseStringUTFChars(asset_path, chars);
  if (asset == nullptr) {
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to open model asset");
    return 0;
  }

  whisper_model_loader loader{};
  loader.context = asset;
  loader.read = asset_read;
  loader.eof = asset_eof;
  loader.close = asset_close;

  whisper_log_set(android_log_callback, nullptr);

  whisper_context_params context_params = whisper_context_default_params();
  context_params.use_gpu = false;

  whisper_context* context = whisper_init_with_params(&loader, context_params);
  if (context == nullptr) {
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to load model from asset");
    return 0;
  }
  return reinterpret_cast<jlong>(context);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_feinelsora_speech_WhisperNative_nativeTranscribe(
    JNIEnv* env, jobject /* thiz */, jlong context_handle, jfloatArray samples_array, jint threads) {
  auto* context = reinterpret_cast<whisper_context*>(context_handle);
  if (context == nullptr || samples_array == nullptr) {
    return nullptr;
  }

  const jsize sample_count = env->GetArrayLength(samples_array);
  if (sample_count <= 0) {
    return env->NewStringUTF("");
  }

  jfloat* samples = env->GetFloatArrayElements(samples_array, nullptr);
  if (samples == nullptr) {
    return nullptr;
  }

  whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
  params.language = "ar";
  params.detect_language = false;
  params.translate = false;
  params.n_threads = threads > 0 ? threads : 4;
  params.no_context = true;
  params.no_timestamps = true;
  params.single_segment = true;
  params.suppress_nst = true;
  params.temperature = 0.0f;
  params.temperature_inc = 0.0f;
  params.greedy.best_of = 1;
  params.print_progress = false;
  params.print_realtime = false;
  params.print_timestamps = false;
  params.print_special = false;

  whisper_reset_timings(context);
  const int result = whisper_full(context, params, samples, sample_count);
  env->ReleaseFloatArrayElements(samples_array, samples, JNI_ABORT);

  if (result != 0) {
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "whisper_full failed with code %d", result);
    return nullptr;
  }
  whisper_print_timings(context);

  std::string text;
  const int segment_count = whisper_full_n_segments(context);
  for (int i = 0; i < segment_count; ++i) {
    const char* segment = whisper_full_get_segment_text(context, i);
    if (segment != nullptr) {
      text += segment;
    }
  }

  return env->NewStringUTF(trim(text).c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_feinelsora_speech_WhisperNative_nativeFree(
    JNIEnv* /* env */, jobject /* thiz */, jlong context_handle) {
  auto* context = reinterpret_cast<whisper_context*>(context_handle);
  if (context != nullptr) {
    whisper_free(context);
  }
}
