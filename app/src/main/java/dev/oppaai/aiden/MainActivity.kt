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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var web: WebView
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: String? = null
    companion object {
        @Volatile var current: MainActivity? = null
        val syncing = AtomicBoolean(false)
    }
    override fun onResume() { super.onResume(); current = this }
    override fun onPause() { if (current === this) current = null; super.onPause() }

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
            ttsReady = true
            pendingSpeech?.let { speakNow(it); pendingSpeech = null }
        }
    }

    private fun js(code: String) { val a = current ?: this; a.runOnUiThread { a.web.evaluateJavascript(code, null) } }
    private fun speakNow(text: String) {
        text.chunked(3500).forEachIndexed { i, chunk ->
            tts?.speak(chunk, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "aiden-$i")
        }
    }
    private fun esc(s: String) = s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n")

    inner class Bridge {
        @JavascriptInterface fun speak(text: String) {
            if (ttsReady) speakNow(text) else pendingSpeech = text
        }
        @JavascriptInterface fun hideOverlay() {
            stopService(Intent(this@MainActivity, OverlayService::class.java))
        }
        @JavascriptInterface fun modelStatus(): String {
            val f = File(filesDir, "models/gemma-4-E2B-it.litertlm")
            return if (f.exists()) "Model ready: ${f.length() / 1024 / 1024} MB" else "Model not synced yet"
        }
        @JavascriptInterface fun syncModel(url: String) {
            if (!syncing.compareAndSet(false, true)) {
                js("onSyncProgress('Sync already running')"); return
            }
            thread {
                try {
                    val dir = File(filesDir, "models").apply { mkdirs() }
                    val tmp = File(dir, "model.part")
                    val out = File(dir, "gemma-4-E2B-it.litertlm")
                    val conn = URL(url).openConnection().apply {
                        connectTimeout = 15000; readTimeout = 60000
                    }
                    conn.getInputStream().use { input ->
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
                    if (!tmp.renameTo(out)) throw IllegalStateException("could not install model file")
                    val hex = sha.digest().joinToString("") { "%02x".format(it) }
                    js("onSyncProgress('Synced. SHA-256 ${esc(hex.take(16))}...')")
                } catch (e: Exception) {
                    js("onSyncProgress('Sync failed: ${esc(e.message ?: "error")}')")
                } finally { syncing.set(false) }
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
