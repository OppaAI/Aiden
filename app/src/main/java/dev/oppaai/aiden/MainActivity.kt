package dev.oppaai.aiden

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.webkit.JavascriptInterface
import android.webkit.WebView
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var web: WebView
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.addJavascriptInterface(Bridge(), "AidenNative")
        setContentView(web)
        web.loadUrl("file:///android_asset/www/index.html")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.UK
            tts?.setPitch(1.1f)
            tts?.setSpeechRate(1.0f)
        }
    }

    private fun js(code: String) = runOnUiThread { web.evaluateJavascript(code, null) }
    private fun esc(s: String) = s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n")

    inner class Bridge {
        @JavascriptInterface fun speak(text: String) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "aiden")
        }
        @JavascriptInterface fun modelStatus(): String {
            val f = File(filesDir, "models/gemma-4-E2B-it.litertlm")
            return if (f.exists()) "Model ready: ${f.length() / 1024 / 1024} MB" else "Model not synced yet"
        }
        @JavascriptInterface fun syncModel(url: String) {
            thread {
                try {
                    val dir = File(filesDir, "models").apply { mkdirs() }
                    val tmp = File(dir, "model.part")
                    val out = File(dir, "gemma-4-E2B-it.litertlm")
                    URL(url).openStream().use { input ->
                        tmp.outputStream().use { output ->
                            val buf = ByteArray(1024 * 1024); var done = 0L
                            while (true) {
                                val n = input.read(buf); if (n < 0) break
                                output.write(buf, 0, n); done += n
                                if (done % (50L * 1024 * 1024) < buf.size)
                                    js("onSyncProgress('${done / 1024 / 1024} MB downloaded')")
                            }
                        }
                    }
                    val sha = MessageDigest.getInstance("SHA-256")
                    tmp.inputStream().use { s ->
                        val b = ByteArray(1024 * 1024)
                        while (true) { val n = s.read(b); if (n < 0) break; sha.update(b, 0, n) }
                    }
                    tmp.renameTo(out)
                    val hex = sha.digest().joinToString("") { "%02x".format(it) }
                    js("onSyncProgress('Synced. SHA-256 ${esc(hex.take(16))}...')")
                } catch (e: Exception) {
                    js("onSyncProgress('Sync failed: ${esc(e.message ?: "error")}')")
                }
            }
        }
        @JavascriptInterface fun showOverlay() {
            if (!Settings.canDrawOverlays(this@MainActivity)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
            } else {
                startService(Intent(this@MainActivity, OverlayService::class.java))
            }
        }
    }

    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
}
