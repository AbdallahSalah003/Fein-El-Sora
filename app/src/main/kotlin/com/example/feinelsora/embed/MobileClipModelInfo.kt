package com.example.feinelsora.embed

object MobileClipModelInfo {
  const val MODEL_VERSION = "mobileclip2-s0-onnx-v1"
  const val EMBEDDING_DIMENSION = 512
  const val IMAGE_INPUT_SIZE = 256
  const val IMAGE_CHANNELS = 3
  const val TEXT_CONTEXT_LENGTH = 77
  const val IMAGE_INPUT_NAME = "pixel_values"
  const val TEXT_INPUT_NAME = "input_ids"
  const val MODEL_DIR = "models/mobileclip2"
  const val VISUAL_MODEL_FILE = "visual.onnx"
  const val VISUAL_DATA_FILE = "visual.onnx.data"
  const val TEXT_MODEL_FILE = "text.onnx"
  const val TEXT_DATA_FILE = "text.onnx.data"
  const val TOKENIZER_FILE = "tokenizer.json"
}
