# Aiden — Your AI Aide

Private on-device AI aide for Android. Floating avatar, tap to talk,
polite protocol-aide personality ([SOUL.md](SOUL.md)).

## Stack
- **Kotlin** thin native host: TTS, floating overlay, model sync,
  LiteRT-LM bridge (next).
- **JavaScript/HTML/CSS** UI in `app/src/main/assets/www/` — edit `app.js`.
- **Gemma 4 E2B** via LiteRT-LM, on-device, no Python, no cloud.
  Model (~2.58 GB) is **not** in the APK: sync it from home PC /
  Tailscale / LAN on first launch, SHA-256 shown after sync.
- Voice out: phone native TTS, British voice, pitch 1.1.
  Voice in: Gemma 4 E2B native audio (next milestone).

## Status
Shell v0.1: avatar UI, chat stub, TTS, model sync, floating overlay.
Inference wiring is next.

## Build
GitHub Actions CI (`.github/workflows/android.yml`, on main)
builds a debug APK on every push. Locally: Android Studio, or
`gradle assembleDebug` with JDK 17 + Android SDK 35.

Package: `dev.oppaai.aiden` · License: AGPL-3.0
