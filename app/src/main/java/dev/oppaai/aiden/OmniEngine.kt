package dev.oppaai.aiden

/** LFM3-Omni-2B via llama.cpp libmtmd. No Gemma/native-TTS fallback. */
object OmniEngine {
    const val MODEL = "LFM3-Omni-2B-Q4_K_M.gguf"       // ~1.1 GB
    const val MMPROJ = "mmproj-LFM3-Omni-2B-Q4_K_M.gguf" // ~292 MB
    @Volatile var loaded = false; private set
    init { try { System.loadLibrary("aiden_omni"); loaded = true } catch (_: UnsatisfiedLinkError) {} }
    external fun nativeStatus(): String
    /** Returns reply text; speech PCM 24kHz mono s16 via callback file path. */
    external fun nativeTurn(model: String, mmproj: String, prompt: String,
        pcm16k: ByteArray?, jpeg: ByteArray?, speechOutPath: String): String
    fun status() = if (loaded) nativeStatus() else "native lib missing"
}
