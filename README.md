# Fein El Sora (Android App)

Find your photos by simply asking. Speak or type in Egyptian Arabic and let AI find the memories you're looking for.

**Fully offline. Fully on-device.** Your camera roll stays on your phone. No uploads, no cloud processing, no sending your private photos to who-knows-where. Every step from speech recognition to understanding your query and searching your photos runs locally on your device.

Your photos stay yours. Your search stays yours.

### [Demo Video Link](https://youtube.com/shorts/MBHCtHE0fWk?feature=share)

## Architecture

![Architecture](architecture.png)

## Features

- Search your photo library by meaning, not keywords
- Voice input (Egyptian Arabic) or typed text queries
- On-device transcription, query parsing, and CLIP-based photo matching
- Background indexing of the photo library, paused automatically when the
  device is hot or on low battery
- Results grid with full-screen photo preview and horizontal swiping

## Models

| Model | Download |
| --- | --- |
| Whisper-Small Finetuned on 72-hours Egyptian Arabic (speech-to-text) | [LINK](https://huggingface.co/xlpy/whisper-small-egyptian) |
| Gemma 3 1B Q4 (Query Parsing) | [LINK](https://huggingface.co/google/gemma-3-1b-it) |
| MobileCLIP2 (Image Embeddings and Text Embeddings) | [LINK](https://huggingface.co/RuteNL/MobileCLIP2-S0-OpenCLIP-ONNX) |

## Evaluation

The full pipeline (voice → Whisper → Gemma 3 1B → MobileCLIP2-S0 → cosine similarity) was evaluated with recorded Egyptian Arabic voice queries. Each query has its own folder of correct images and all folders are searched together as one gallery.

**Test set:** `20` queries · `80+` images · `1` speaker

| Metric | Score | Meaning |
|---|---|---|
| Recall@`3` | `0.85` | Correct photos found in the top `3`* |
| MRR | `0.86` | How high the first correct photo ranks |

**Note**: Evaluated in Python on Google Colab not on an Android device


## How to Run

Requires JDK 17, CMake, and the NDK version pinned in `app/build.gradle.kts`
(`28.2.13676358`).

1. Clone the repository:

   ```bash
   git clone git@github.com:AbdallahSalah003/Fein-El-Sora.git
   cd Fein-El-Sora
   ```

2. Download the models listed above and place them in
   `app/src/main/assets/models/`, keeping the exact file names and directory
   layout (the entire `models/` directory is git-ignored)

3. Download gradle dependencies:

   ```bash
   ./gradlew tasks
   ```

4. Build the release APK. Signing values come from environment variables:

   ```bash
   KEYSTORE_PASSWORD='…' KEY_ALIAS='…' KEY_PASSWORD='…' \
     ./gradlew :app:assembleRelease
   ```

5. Install on a connected device:

   ```bash
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```

The release APK is signed with `release-key.jks` at the repository root; the
keystore is git-ignored and the environment variables supply its passwords
