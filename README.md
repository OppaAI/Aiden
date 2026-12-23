# Aiden — Your AI Aide

Private on-device AI aide for Android. Floating avatar, tap to talk,
polite protocol-aide personality ([SOUL.md](SOUL.md)).

## Stack
- **Kotlin** thin native host: mic/camera, floating overlay, model sync,
  llama.cpp libmtmd bridge.
- **JavaScript/HTML/CSS** UI in `app/src/main/assets/www/` — edit `app.js`.
- **LFM3-Omni-2B** via llama.cpp libmtmd, on-device, no Python, no cloud.
  Model Q4_K_M ~1.1GB + mmproj ~292MB is **not** in the APK: sync it from home PC /
  Tailscale / LAN on first launch, SHA-256 verified against pinned LiquidAI/LFM3-Omni-2B-GGUF digests before install.
- Voice in: mic 16kHz PCM. Voice out: model 24kHz speech. Camera frame optional.

## Status
Stage 1: mic/camera/model-sync/UI/JNI bridge compile-wired. Stage 2: link llama.cpp libmtmd in CMake (see app/src/main/cpp/CMakeLists.txt), then nativeTurn runs inference. No Gemma/TTS fallback.

## Build
GitHub Actions CI (`.github/workflows/android.yml`, on main)
builds a debug APK on every push. Locally: Android Studio, or
`gradle assembleDebug` with JDK 17 + Android SDK 35.

Package: `dev.oppaai.aiden` · License: AGPL-3.0
