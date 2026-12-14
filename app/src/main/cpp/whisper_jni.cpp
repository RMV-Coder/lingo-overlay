#include <android/asset_manager_jni.h>
#include <jni.h>
#include <algorithm>
#include <memory>
#include <string>
#include <thread>
#include <vector>
#include "whisper.h"

namespace {
size_t read_asset(void *ctx, void *output, size_t count) {
    const auto read = AAsset_read(static_cast<AAsset *>(ctx), output, count);
    return read < 0 ? 0 : static_cast<size_t>(read);
}
bool eof_asset(void *ctx) {
    return AAsset_getRemainingLength64(static_cast<AAsset *>(ctx)) <= 0;
}
void close_asset(void *ctx) { AAsset_close(static_cast<AAsset *>(ctx)); }
}

extern "C" JNIEXPORT jlong JNICALL
Java_dev_lingooverlay_Whisper_open(JNIEnv *env, jobject, jobject assets) {
    auto *manager = AAssetManager_fromJava(env, assets);
    if (!manager) return 0;
    auto *file = AAssetManager_open(manager, "ggml-base-q5_1.bin", AASSET_MODE_STREAMING);
    if (!file) return 0;
    whisper_model_loader loader{file, read_asset, eof_asset, close_asset};
    auto params = whisper_context_default_params();
    params.use_gpu = false;
    return reinterpret_cast<jlong>(whisper_init_with_params(&loader, params));
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_dev_lingooverlay_Whisper_decode(JNIEnv *env, jobject, jlong handle, jfloatArray input, jint hint) {
    auto *ctx = reinterpret_cast<whisper_context *>(handle);
    const int size = env->GetArrayLength(input);
    std::vector<float> samples(size);
    env->GetFloatArrayRegion(input, 0, size, samples.data());
    if (env->ExceptionCheck()) return nullptr;

    auto p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.n_threads = std::clamp(std::thread::hardware_concurrency(), 1u, 4u);
    p.language = hint == 1 ? "tl" : hint == 2 ? "en" : "auto";
    // Whisper normally pads to 30 s. Keep all 4 s of speech plus 3.68 s of
    // padding, leaving the full context available for longer inputs.
    if (size <= 4 * WHISPER_SAMPLE_RATE) p.audio_ctx = 384;
    p.translate = false;
    p.no_context = true;
    p.no_timestamps = true;
    p.print_realtime = p.print_progress = p.print_timestamps = p.print_special = false;
    p.suppress_nst = true;
    p.greedy.best_of = 1;
    p.temperature_inc = 0;
    if (whisper_full(ctx, p, samples.data(), size) != 0) return nullptr;

    std::string text;
    for (int i = 0; i < whisper_full_n_segments(ctx); ++i) {
        text += whisper_full_get_segment_text(ctx, i);
    }
    // JNI strings use modified UTF-8. Let Kotlin decode normal UTF-8, including emoji.
    auto bytes = env->NewByteArray(static_cast<jsize>(text.size()));
    if (bytes) env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(text.size()),
                                       reinterpret_cast<const jbyte *>(text.data()));
    return bytes;
}

extern "C" JNIEXPORT void JNICALL
Java_dev_lingooverlay_Whisper_free(JNIEnv *, jobject, jlong handle) {
    whisper_free(reinterpret_cast<whisper_context *>(handle));
}
