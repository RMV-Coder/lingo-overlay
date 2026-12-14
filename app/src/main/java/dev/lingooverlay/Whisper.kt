package dev.lingooverlay

import android.content.res.AssetManager
import java.io.Closeable

/** Owned exclusively by the inference worker, including initialization and cleanup. */
class Whisper(assets: AssetManager) : Closeable {
    private var handle = open(assets).also { check(it != 0L) { "Could not load Whisper" } }

    fun transcribe(samples: FloatArray, language: String): String {
        check(handle != 0L)
        val hint = when (language) {
            "tl" -> 1
            "en" -> 2
            else -> 0
        }
        return checkNotNull(decode(handle, samples, hint)).toString(Charsets.UTF_8).trim()
    }

    override fun close() {
        if (handle != 0L) free(handle)
        handle = 0
    }

    private external fun open(assets: AssetManager): Long
    private external fun decode(handle: Long, samples: FloatArray, hint: Int): ByteArray?
    private external fun free(handle: Long)

    companion object {
        init { System.loadLibrary("lingo") }
    }
}
