package dev.oppaai.aiden

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.*
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import java.io.*
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class MainActivity : Activity(), LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle get() = registry
    private lateinit var web: WebView
    @Volatile private var recording = false
    @Volatile private var recordSession = 0
    @Volatile private var stoppedByLifecycle = false
    @Volatile private var lastJpeg: ByteArray? = null
    @Volatile private var cameraOn = false
    @Volatile private var cameraForeground = true
    @Volatile private var cameraGeneration = 0
    private var analysisExecutor: ExecutorService? = null // main thread only
    private val retiredExecutors = mutableListOf<ExecutorService>() // main thread only
    companion object { @Volatile var current: MainActivity? = null
        private val syncing = AtomicBoolean(false) // process-wide: survives recreation
        @Volatile var syncStatus: String? = null } // last sync state, for recreated activity

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); registry.currentState = androidx.lifecycle.Lifecycle.State.CREATED
        web = WebView(this); web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.addJavascriptInterface(Bridge(), "AidenNative"); setContentView(web)
        web.loadUrl("file:///android_asset/www/index.html")
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA), 1)
    }
    override fun onResume() { super.onResume(); current = this; cameraForeground = true
        registry.currentState = androidx.lifecycle.Lifecycle.State.RESUMED
        syncStatus?.let { web.postDelayed({ // deliver shared sync state after recreation
            if (current === this) { val latest = syncStatus // read at run time, not capture time
                if (latest != null) { js("onSyncProgress('${esc(latest)}')")
                    // Clear only what was delivered; preserve a newer update.
                    if (!syncing.get() && syncStatus === latest) syncStatus = null } } }, 600) } }
    override fun onPause() { if (current === this) current = null
        registry.currentState = androidx.lifecycle.Lifecycle.State.STARTED; super.onPause() }
    override fun onStop() { stoppedByLifecycle = true; recording = false // even if a stop tap raced ahead
        cameraForeground = false; lastJpeg = null
        registry.currentState = androidx.lifecycle.Lifecycle.State.CREATED; super.onStop() }
    override fun onDestroy() { registry.currentState = androidx.lifecycle.Lifecycle.State.DESTROYED
        // DESTROYED unbinds CameraX, so executors can shut down now.
        analysisExecutor?.shutdown(); analysisExecutor = null; shutdownRetired(); super.onDestroy() }

    private fun js(code: String) = runOnUiThread { web.evaluateJavascript(code, null) }
    // Sync worker may outlive its activity: route to whichever activity is current now.
    private fun syncProgress(msg: String) { syncStatus = msg
        (current ?: this).js("onSyncProgress('${esc(msg)}')") }
    private fun esc(s: String) = s.replace("\\","\\\\").replace("'","\\'").replace("\n","\\n")
    private fun modelFile(n: String) = File(filesDir, "models/$n")

    // An executor may only shut down after its camera is unbound, or CameraX
    // can dispatch a frame to a dead executor. A superseded stop retires its
    // executor here; the next unbindAll (start, stop, or destroy) drains it.
    private fun retireExecutor(e: ExecutorService?) { if (e != null) retiredExecutors.add(e) }
    private fun shutdownRetired() { retiredExecutors.forEach { it.shutdown() }; retiredExecutors.clear() }

    private fun startCamera() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            js("onCameraState(false);onStatus('Camera permission needed')"); return }
        val gen = ++cameraGeneration
        val fut = ProcessCameraProvider.getInstance(this)
        fut.addListener({
            // Superseded by cameraOff/newer start: no executor created yet, and
            // the superseding operation drains any retired executors on unbind.
            if (gen != cameraGeneration) return@addListener
            var provider: ProcessCameraProvider? = null
            var previous: ExecutorService? = null
            var executor: ExecutorService? = null
            try { provider = fut.get()
                val analysis = ImageAnalysis.Builder().setBackpressureStrategy(
                    ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                previous = analysisExecutor
                val newExecutor = Executors.newSingleThreadExecutor()
                executor = newExecutor; analysisExecutor = newExecutor
                analysis.setAnalyzer(newExecutor) { proxy ->
                    try { val jpeg = proxyToJpeg(proxy)
                        // Reject late frames from a stopped/superseded camera session.
                        if (gen == cameraGeneration && cameraOn && cameraForeground) lastJpeg = jpeg
                    } finally { proxy.close() } }
                provider.unbindAll()
                // Previous camera is unbound now: safe to shut its executor down.
                previous?.shutdown(); shutdownRetired()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, analysis)
                cameraOn = true
                js("onCameraState(true);onStatus('Camera on: frame attached to next turn')")
            } catch (e: Exception) { cameraOn = false
                if (analysisExecutor === executor) analysisExecutor = null
                // Unbind before shutting any executor down. If even that fails,
                // retire them for the next successful unbind instead of leaking.
                try { provider?.unbindAll()
                    executor?.shutdown(); previous?.shutdown(); shutdownRetired()
                } catch (_: Exception) { retireExecutor(executor); retireExecutor(previous) }
                js("onCameraState(false);onStatus('Camera failed: ${esc(e.message ?: "error")}')") }
        }, ContextCompat.getMainExecutor(this))
    }
    private fun stopCamera() {
        val gen = ++cameraGeneration // invalidate in-flight analyzer results
        cameraOn = false; lastJpeg = null
        val executor = analysisExecutor; analysisExecutor = null
        val fut = ProcessCameraProvider.getInstance(this)
        fut.addListener({
            // Newer start/stop owns the camera and will unbind it: retire this
            // executor so that unbind drains it, instead of leaking the thread
            // or shutting it down while frames can still be dispatched.
            if (gen != cameraGeneration) { retireExecutor(executor); return@addListener }
            try { fut.get().unbindAll() } catch (_: Exception) {}
            finally { executor?.shutdown(); shutdownRetired() } // after unbind
        }, ContextCompat.getMainExecutor(this))
    }
    private fun proxyToJpeg(p: ImageProxy): ByteArray? {
        if (p.format != ImageFormat.YUV_420_888) return null
        val w = p.width; val h = p.height
        val nv21 = ByteArray(w * h * 3 / 2)
        val yp = p.planes[0]; val up = p.planes[1]; val vp = p.planes[2]
        for (row in 0 until h) for (col in 0 until w)
            nv21[row * w + col] = yp.buffer.get(row * yp.rowStride + col * yp.pixelStride)
        var i = w * h
        for (row in 0 until h / 2) for (col in 0 until w / 2) {
            nv21[i++] = vp.buffer.get(row * vp.rowStride + col * vp.pixelStride)
            nv21[i++] = up.buffer.get(row * up.rowStride + col * up.pixelStride) }
        val out = ByteArrayOutputStream()
        YuvImage(nv21, ImageFormat.NV21, p.width, p.height, null)
            .compressToJpeg(Rect(0,0,p.width,p.height), 80, out)
        return out.toByteArray()
    }
    private fun recordAndTurn(useCamera: Boolean) {
        if (!registry.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            js("onStatus('Mic permission needed')"); return }
        stoppedByLifecycle = false
        recording = true; val session = ++recordSession; js("onStatus('Listening… tap avatar to stop')")
        thread {
            val rate = 16000
            val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT)
            val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate*2))
            val buf = ByteArrayOutputStream(); val chunk = ByteArray(3200)
            var failed = false
            try { rec.startRecording()
                while (recording && session == recordSession && buf.size() < rate * 2 * 20) { // 20s cap
                    val n = rec.read(chunk, 0, chunk.size)
                    if (n < 0) { failed = true; break } // e.g. ERROR_DEAD_OBJECT: recreate next tap
                    if (n > 0) buf.write(chunk, 0, n) }
            } catch (_: Exception) { failed = true }
            finally { if (session == recordSession) recording = false
                try { rec.stop() } catch (_: Exception) {}; rec.release() }
            if (failed) js("onStatus('Mic error — tap avatar to retry')")
            // Skip the turn if onStop ended capture, or a newer session superseded this one.
            else if (session == recordSession && !stoppedByLifecycle)
                turn("", buf.toByteArray(),
                    if (useCamera && cameraOn && cameraForeground) lastJpeg else null)
            // Lifecycle-cancelled: say so instead of leaving "Listening..." up.
            // Session-scoped, so an older session cannot overwrite a newer one.
            else if (session == recordSession)
                js("onStatus('Recording cancelled - tap avatar to talk')")
        }
    }
    private fun turn(text: String, pcm: ByteArray?, jpeg: ByteArray?) {
        js("onStatus('Thinking…')")
        thread {
            val speech = File(cacheDir, "reply-24k.pcm")
            val reply = OmniEngine.nativeTurn(modelFile(OmniEngine.MODEL).absolutePath,
                modelFile(OmniEngine.MMPROJ).absolutePath,
                "You are Aiden, polite protocol aide. Short reply, user language. $text",
                pcm, jpeg, speech.absolutePath)
            js("onReply('${esc(reply)}')")
            if (speech.exists() && speech.length() > 0) play24k(speech)
        }
    }
    private fun play24k(f: File) {
        val data = f.readBytes()
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(24000)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(data.size).setTransferMode(AudioTrack.MODE_STATIC).build()
        track.write(data, 0, data.size); track.play()
    }
    inner class Bridge {
        @JavascriptInterface fun modelStatus(): String {
            val m = modelFile(OmniEngine.MODEL); val p = modelFile(OmniEngine.MMPROJ)
            return if (m.exists() && p.exists())
                "LFM3-Omni ready: ${(m.length()+p.length())/1024/1024} MB · ${OmniEngine.status()}"
            else "LFM3-Omni not synced (model ${m.exists()}, mmproj ${p.exists()})"
        }
        @JavascriptInterface fun syncModel(base: String) {
            if (!syncing.compareAndSet(false, true)) {
                js("onSyncProgress('${esc(syncStatus ?: "Sync running")}')"); return }
            thread { try {
                for (name in listOf(OmniEngine.MODEL, OmniEngine.MMPROJ)) {
                    val dir = File(filesDir, "models").apply { mkdirs() }
                    val tmp = File(dir, "$name.part"); val out = File(dir, name)
                    URL(base.trimEnd('/') + "/" + name).openConnection().apply {
                        connectTimeout = 15000; readTimeout = 60000 }.getInputStream().use { input ->
                        tmp.outputStream().use { o -> val b = ByteArray(1 shl 20); var done = 0L
                            while (true) { val n = input.read(b); if (n < 0) break
                                o.write(b,0,n); done += n
                                if (done % (50L shl 20) < b.size)
                                    syncProgress("$name ${done/1024/1024} MB") } } }
                    val sha = MessageDigest.getInstance("SHA-256")
                    tmp.inputStream().use { s -> val b = ByteArray(1 shl 20)
                        while (true) { val n = s.read(b); if (n < 0) break; sha.update(b,0,n) } }
                    val digest = sha.digest().joinToString(""){"%02x".format(it)}
                    if (tmp.length() != OmniEngine.EXPECTED_SIZE[name] ||
                        digest != OmniEngine.EXPECTED_SHA256[name]) {
                        tmp.delete(); error("$name SHA-256/size mismatch, not installed") }
                    check(tmp.renameTo(out)) { "install $name failed" }
                    syncProgress("$name SHA-256 verified ${digest.take(16)}…")
                }
                syncProgress("Sync complete: both files SHA-256 verified")
                } catch (e: Exception) { syncProgress("Sync failed: ${e.message ?: "error"}") }
                finally { syncing.set(false) } }
        }
        @JavascriptInterface fun talk(useCamera: Boolean) {
            if (recording) recording = false else recordAndTurn(useCamera) }
        @JavascriptInterface fun ask(text: String, useCamera: Boolean) =
            turn(text, null, if (useCamera && cameraOn && cameraForeground) lastJpeg else null)
        @JavascriptInterface fun cameraOn() = runOnUiThread { startCamera() }
        @JavascriptInterface fun cameraOff() = runOnUiThread { stopCamera() }
        @JavascriptInterface fun showOverlay() {
            if (!Settings.canDrawOverlays(this@MainActivity))
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            else startService(Intent(this@MainActivity, OverlayService::class.java)) }
        @JavascriptInterface fun hideOverlay() =
            stopService(Intent(this@MainActivity, OverlayService::class.java))
    }
}
