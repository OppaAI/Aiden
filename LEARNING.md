# Learning by reading Aiden

You know Python. Read in this order:

1. `app/src/main/assets/www/app.js` — JavaScript UI logic.
   - `const` ≈ Python variable you do not reassign.
   - `document.getElementById('chat')` ≈ find UI element by id.
   - `addEventListener('click', () => {...})` ≈ button callback.
   - `window.AidenNative` = bridge into Kotlin.
2. `app/src/main/assets/www/index.html` — page structure.
3. `app/src/main/assets/www/style.css` — colours/layout.
4. `app/src/main/java/dev/oppaai/aiden/MainActivity.kt` — Kotlin host.
   - `fun` ≈ Python `def`, `val` ≈ const, `var` ≈ variable.
   - `@JavascriptInterface` = JS may call this Kotlin function.
   - TTS, model download, overlay permission live here.
5. `OverlayService.kt` — floating avatar over other apps.
6. `.github/workflows/android.yml` — CI builds APK on push.

Rule: UI/personality changes in JS. Phone hardware/model in Kotlin.
