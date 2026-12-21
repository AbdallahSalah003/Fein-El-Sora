#include <jni.h>

#include <android/log.h>

#include <algorithm>
#include <cstdint>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"

namespace {

constexpr const char* kLogTag = "LlamaJNI";
constexpr int32_t kDefaultContextSize = 2048;
constexpr int32_t kDefaultBatchSize = 512;

struct LlamaSession {
  llama_model* model = nullptr;
  llama_context* context = nullptr;
  int32_t threads = 2;
  int32_t context_size = kDefaultContextSize;
};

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

bool jstring_to_utf8(JNIEnv* env, jstring value, std::string& out) {
  if (value == nullptr) {
    return false;
  }
  const char* chars = env->GetStringUTFChars(value, nullptr);
  if (chars == nullptr) {
    return false;
  }
  out.assign(chars);
  env->ReleaseStringUTFChars(value, chars);
  return true;
}

std::string detokenize(const llama_vocab* vocab, const std::vector<llama_token>& tokens) {
  if (tokens.empty()) {
    return {};
  }
  const int32_t required =
      -llama_detokenize(vocab, tokens.data(), static_cast<int32_t>(tokens.size()), nullptr, 0,
                        true, false);
  if (required <= 0) {
    return {};
  }
  std::string text(static_cast<size_t>(required), '\0');
  const int32_t written =
      llama_detokenize(vocab, tokens.data(), static_cast<int32_t>(tokens.size()), text.data(),
                       required, true, false);
  if (written < 0) {
    return {};
  }
  text.resize(static_cast<size_t>(written));
  return text;
}

std::string apply_chat_template(const llama_model* model,
                                const std::vector<std::string>& roles,
                                const std::vector<std::string>& contents) {
  std::vector<llama_chat_message> messages;
  messages.reserve(roles.size());
  for (size_t i = 0; i < roles.size(); ++i) {
    messages.push_back({roles[i].c_str(), contents[i].c_str()});
  }

  const char* tmpl = llama_model_chat_template(model, nullptr);
  if (tmpl == nullptr) {
    tmpl = "<start_of_turn>";
  }

  int32_t length = llama_chat_apply_template(tmpl, messages.data(), messages.size(), true,
                                             nullptr, 0);
  if (length <= 0) {
    return {};
  }
  std::string prompt(static_cast<size_t>(length), '\0');
  int32_t written = llama_chat_apply_template(tmpl, messages.data(), messages.size(), true,
                                              prompt.data(), length);
  if (written < 0) {
    return {};
  }
  if (written > length) {
    prompt.resize(static_cast<size_t>(written));
    written = llama_chat_apply_template(tmpl, messages.data(), messages.size(), true,
                                        prompt.data(), written);
    if (written < 0) {
      return {};
    }
  }
  prompt.resize(static_cast<size_t>(written));
  return prompt;
}

bool decode_tokens(llama_context* ctx,
                   llama_batch_ext* batch,
                   const std::vector<llama_token>& tokens,
                   int32_t start_pos,
                   int32_t batch_size,
                   int32_t* out_pos) {
  int32_t n_past = start_pos;
  for (int32_t offset = 0; offset < static_cast<int32_t>(tokens.size()); offset += batch_size) {
    const int32_t chunk = std::min(batch_size, static_cast<int32_t>(tokens.size()) - offset);
    llama_batch_ext_clear(batch);
    for (int32_t i = 0; i < chunk; ++i) {
      const int32_t index = llama_batch_ext_add_token(batch, 0, tokens[offset + i]);
      if (index < 0) {
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to add token to batch: %d", index);
        return false;
      }
      const llama_pos pos = n_past + i;
      if (!llama_batch_ext_set_pos(batch, index, &pos)) {
        __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to set token position");
        return false;
      }
    }
    if (!llama_batch_ext_set_output_logits(batch, chunk - 1, true)) {
      __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to request logits");
      return false;
    }
    const int32_t result = llama_process(ctx, LLAMA_PROCESS_TYPE_DECODE, batch);
    if (result != 0) {
      __android_log_print(ANDROID_LOG_ERROR, kLogTag, "llama_process failed: %d", result);
      return false;
    }
    n_past += chunk;
  }
  *out_pos = n_past;
  return true;
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_feinelsora_query_GemmaNative_nativeLoadModel(
    JNIEnv* env, jobject /* thiz */, jstring model_path, jint threads, jint context_size,
    jint batch_size) {
  if (model_path == nullptr) {
    return 0;
  }

  std::string path;
  if (!jstring_to_utf8(env, model_path, path)) {
    return 0;
  }

  static std::once_flag init_flag;
  std::call_once(init_flag, [] {
    llama_log_set(android_log_callback, nullptr);
    llama_backend_init();
  });

  llama_model_params model_params = llama_model_default_params();
  model_params.n_gpu_layers = 0;

  llama_model* model = llama_model_load_from_file(path.c_str(), model_params);
  if (model == nullptr) {
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to load model from %s", path.c_str());
    return 0;
  }

  const int32_t resolved_threads = threads > 0 ? threads : 2;
  const int32_t resolved_context =
      context_size > 0 ? context_size : kDefaultContextSize;
  const int32_t resolved_batch = batch_size > 0 ? batch_size : kDefaultBatchSize;

  llama_context_params context_params = llama_context_default_params();
  context_params.n_ctx = static_cast<uint32_t>(resolved_context);
  context_params.n_batch = static_cast<uint32_t>(resolved_batch);
  context_params.n_ubatch = static_cast<uint32_t>(resolved_batch);
  context_params.n_seq_max = 1;
  context_params.n_threads = resolved_threads;
  context_params.n_threads_batch = resolved_threads;
  context_params.offload_kqv = false;
  context_params.no_perf = true;

  llama_context* context = llama_init_from_model(model, context_params);
  if (context == nullptr) {
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to create llama context");
    llama_model_free(model);
    return 0;
  }

  auto* session = new LlamaSession();
  session->model = model;
  session->context = context;
  session->threads = resolved_threads;
  session->context_size = resolved_context;
  __android_log_print(ANDROID_LOG_INFO, kLogTag,
                      "Loaded Gemma model: threads=%d n_ctx=%d n_batch=%d", resolved_threads,
                      resolved_context, resolved_batch);
  return reinterpret_cast<jlong>(session);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_feinelsora_query_GemmaNative_nativeParse(
    JNIEnv* env, jobject /* thiz */, jlong handle, jobjectArray roles_array,
    jobjectArray contents_array, jint max_tokens) {
  auto* session = reinterpret_cast<LlamaSession*>(handle);
  if (session == nullptr || session->model == nullptr || session->context == nullptr ||
      roles_array == nullptr || contents_array == nullptr) {
    return nullptr;
  }

  const jsize message_count = env->GetArrayLength(roles_array);
  if (message_count <= 0 || env->GetArrayLength(contents_array) != message_count) {
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Invalid chat message arrays");
    return nullptr;
  }

  std::vector<std::string> roles;
  std::vector<std::string> contents;
  roles.reserve(static_cast<size_t>(message_count));
  contents.reserve(static_cast<size_t>(message_count));
  for (jsize i = 0; i < message_count; ++i) {
    auto role = static_cast<jstring>(env->GetObjectArrayElement(roles_array, i));
    auto content = static_cast<jstring>(env->GetObjectArrayElement(contents_array, i));
    std::string role_str;
    std::string content_str;
    const bool ok = jstring_to_utf8(env, role, role_str) &&
                    jstring_to_utf8(env, content, content_str);
    if (role != nullptr) env->DeleteLocalRef(role);
    if (content != nullptr) env->DeleteLocalRef(content);
    if (!ok) {
      __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to read chat message");
      return nullptr;
    }
    roles.push_back(std::move(role_str));
    contents.push_back(std::move(content_str));
  }

  const std::string prompt = apply_chat_template(session->model, roles, contents);
  if (prompt.empty()) {
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to apply chat template");
    return nullptr;
  }

  const llama_vocab* vocab = llama_model_get_vocab(session->model);
  const int32_t n_prompt =
      -llama_tokenize(vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()), nullptr, 0,
                      true, true);
  if (n_prompt <= 0) {
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to tokenize prompt");
    return nullptr;
  }

  const int32_t resolved_max_tokens = std::max(1, std::min(static_cast<int32_t>(max_tokens), 512));
  if (n_prompt + resolved_max_tokens >= session->context_size) {
    __android_log_print(ANDROID_LOG_ERROR, kLogTag,
                        "Prompt too long: prompt=%d max_tokens=%d n_ctx=%d", n_prompt,
                        resolved_max_tokens, session->context_size);
    return nullptr;
  }

  std::vector<llama_token> prompt_tokens(static_cast<size_t>(n_prompt));
  if (llama_tokenize(vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()),
                     prompt_tokens.data(), n_prompt, true, true) < 0) {
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "Failed to tokenize prompt into buffer");
    return nullptr;
  }

  llama_memory_clear(llama_get_memory(session->context), false);

  llama_batch_ext* batch = llama_batch_ext_init(session->context);
  if (batch == nullptr) {
    return nullptr;
  }
  auto batch_guard = std::unique_ptr<llama_batch_ext, decltype(&llama_batch_ext_free)>(
      batch, llama_batch_ext_free);

  llama_sampler_chain_params sampler_params = llama_sampler_chain_default_params();
  sampler_params.no_perf = true;
  llama_sampler* sampler = llama_sampler_chain_init(sampler_params);
  if (sampler == nullptr) {
    return nullptr;
  }
  auto sampler_guard = std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)>(
      sampler, llama_sampler_free);
  llama_sampler_chain_add(sampler, llama_sampler_init_greedy());

  const uint32_t batch_size = static_cast<uint32_t>(std::min(kDefaultBatchSize, session->context_size));
  int32_t n_past = 0;
  if (!decode_tokens(session->context, batch, prompt_tokens, 0, static_cast<int32_t>(batch_size),
                     &n_past)) {
    return nullptr;
  }

  std::vector<llama_token> generated;
  generated.reserve(static_cast<size_t>(resolved_max_tokens));
  for (int32_t i = 0; i < resolved_max_tokens && n_past < session->context_size; ++i) {
    const llama_token token = llama_sampler_sample(sampler, session->context, -1);
    if (llama_vocab_is_eog(vocab, token)) {
      break;
    }
    generated.push_back(token);

    llama_batch_ext_clear(batch);
    const int32_t index = llama_batch_ext_add_token(batch, 0, token);
    if (index < 0) {
      return nullptr;
    }
    const llama_pos pos = n_past;
    if (!llama_batch_ext_set_pos(batch, index, &pos) ||
        !llama_batch_ext_set_output_logits(batch, index, true)) {
      return nullptr;
    }
    const int32_t result = llama_process(session->context, LLAMA_PROCESS_TYPE_DECODE, batch);
    if (result != 0) {
      __android_log_print(ANDROID_LOG_ERROR, kLogTag, "llama_process generation failed: %d",
                          result);
      return nullptr;
    }
    ++n_past;
  }

  const std::string output = detokenize(vocab, generated);
  __android_log_print(ANDROID_LOG_DEBUG, kLogTag, "Generated %zu tokens: %s", generated.size(),
                      output.c_str());
  return env->NewStringUTF(output.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_feinelsora_query_GemmaNative_nativeFree(JNIEnv* /* env */, jobject /* thiz */,
                                                         jlong handle) {
  auto* session = reinterpret_cast<LlamaSession*>(handle);
  if (session == nullptr) {
    return;
  }
  if (session->context != nullptr) {
    llama_free(session->context);
  }
  if (session->model != nullptr) {
    llama_model_free(session->model);
  }
  delete session;
}
