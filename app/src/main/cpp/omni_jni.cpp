#include <jni.h>
#include <string>
// Stage 1 bridge. Stage 2 replaces bodies with libmtmd:
// mtmd_init_from_file(mmproj, model), mtmd_helper_bitmap_init_from_buf
// (jpeg / 16kHz wav), mtmd_tokenize, mtmd_helper_eval_chunks, sampler loop,
// interleaved speech codes -> LiquidCodec decode -> 24kHz PCM file.
extern "C" JNIEXPORT jstring JNICALL
Java_dev_oppaai_aiden_OmniEngine_nativeStatus(JNIEnv* e, jobject) {
    return e->NewStringUTF("LFM3-Omni bridge built; libmtmd link pending (stage 2)");
}
extern "C" JNIEXPORT jstring JNICALL
Java_dev_oppaai_aiden_OmniEngine_nativeTurn(JNIEnv* e, jobject, jstring, jstring,
    jstring, jbyteArray, jbyteArray, jstring) {
    return e->NewStringUTF("ERROR: libmtmd not linked yet (stage 2). Model files synced OK.");
}
