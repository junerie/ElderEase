# ElderEase v2.0 - 100% On-Device AI & Hybrid RAG Senior Companion

## Overview

ElderEase is a privacy-first, voice-capable Android companion designed for elderly users living independently. Version 2.0 replaces all legacy cloud/Aimybox stubs with a **100% on-device AI & Hybrid RAG architecture**:

- **On-Device Hybrid RAG (Zero Server / Zero Cloud):**
  - **Room + SQLite FTS4** stores medications, daily well-being logs, caregiver/medical notes, chat history, and chunked senior care guides.
  - **Bilingual (English + Tagalog/Taglish) Dense Feature-Hashing Embeddings + Okapi BM25** combined via **Reciprocal Rank Fusion (RRF)** for fast (<20ms) accurate retrieval on exact pill names, dosages, and symptoms.
- **100% Offline Local SLM (MediaPipe Tasks GenAI + Gemma):**
  - Supports importing open-weights **Gemma `.task` / `.bin`** quantized models (e.g., Gemma 3 1B INT4 or Gemma 2 2B) directly in **Settings & Offline AI Model**, with GPU/CPU fallback and token streaming.
  - Includes a deterministic **GroundedOfflineResponder** so every feature works immediately out-of-the-box even before a `.task` model is imported.
- **Safety-First Design:**
  - Deterministic red-flag emergency guardrails (chest pain, breathing difficulty, fainting, stroke signs, severe fall/bleeding in English & Taglish) surface an immediate **EMERGENCY SOS** call action.
  - Large high-contrast touch targets, optional **Large Text** mode, **Voice Feedback** (TTS), and **SpeechRecognizer** voice Q&A.

## Tech Stack

- **Kotlin 2.0.21 + Jetpack Compose (Material 3, Compose BOM 2025.05.00)**
- **Room 2.7.1 + KSP + FTS4**
- **MediaPipe Tasks GenAI (`com.google.mediapipe:tasks-genai:0.10.24`)**
- **Android DataStore Preferences**
- **Android `SpeechRecognizer` & `TextToSpeech` + `AlarmManager`**

## Importing a Local Gemma Model (Optional for Generative AI)

1. Download an open-weights MediaPipe-compatible quantized Gemma `.task` model (e.g., `gemma3-1b-it-int4.task` from Hugging Face or Kaggle LiteRT) onto your Android device.
2. Open **ElderEase -> Settings & Offline AI Model**.
3. Tap **Import .task/.bin** and select the downloaded file.
4. Once loaded, **Chat with AI Companion** and **Speak** will stream grounded responses using your local Gemma model completely offline.

## Building & Running Tests

```powershell
# Run unit tests + Golden RAG Retrieval Eval
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot" # or your JDK 17/21 path
.\gradlew.bat :app:testDebugUnitTest --no-daemon

# Build Debug APK
.\gradlew.bat :app:assembleDebug --no-daemon
```
