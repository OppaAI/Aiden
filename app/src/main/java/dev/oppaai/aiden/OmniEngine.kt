package dev.oppaai.aiden

/** LFM3-Omni-2B via llama.cpp libmtmd. No Gemma/native-TTS fallback. */
object OmniEngine {
    const val MODEL = "LFM3-Omni-2B-Q4_K_M.gguf"       // ~1.1 GB
    const val MMPROJ = "mmproj-LFM3-Omni-2B-Q4_K_M.gguf" // ~292 MB
    // Pinned LiquidAI/LFM3-Omni-2B-GGUF Q4_K_M pair; sync rejects mismatch.
    val EXPECTED_SHA256 = mapOf(
        MODEL to "9f8d30e9d4fd7a9349d586e077988229b3ca0a0e4ad730897563d1eccc9893e2",
        MMPROJ to "0a746c0794782a16d4456b230c2a0b5888a2d94a6677211edbed7d7a4177a39a")
    val EXPECTED_SIZE = mapOf(MODEL to 1099630080L, MMPROJ to 291586720L)
    @Volatile var loaded = false; private set
    init { try { System.loadLibrary("aiden_omni"); loaded = true } catch (_: UnsatisfiedLinkError) {} }
    external fun nativeStatus(): String
    /** Returns reply text; speech PCM 24kHz mono s16 via callback file path. */
    external fun nativeTurn(model: String, mmproj: String, prompt: String,
        pcm16k: ByteArray?, jpeg: ByteArray?, speechOutPath: String): String
    fun status() = if (loaded) nativeStatus() else "native lib missing"
}
