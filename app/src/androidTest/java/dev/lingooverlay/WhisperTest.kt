package dev.lingooverlay

import android.test.InstrumentationTestCase
import java.nio.ByteBuffer
import java.nio.ByteOrder

@Suppress("DEPRECATION")
class WhisperTest : InstrumentationTestCase() {
    fun testBundledModelUnderstandsEnglishPlayback() {
        val wav = instrumentation.context.assets.open("jfk.wav").use { it.readBytes() }
        val data = wav.toString(Charsets.ISO_8859_1).indexOf("data")
        check(data >= 0)
        val pcm = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        pcm.position(data + 8)
        val samples = FloatArray(pcm.remaining() / 2) { pcm.short / 32768f }
        Whisper(instrumentation.targetContext.assets).use { engine ->
            val text = engine.transcribe(samples, "en")
            assertTrue("Expected country in sample transcription: $text", text.contains("country", true))
            val start = System.nanoTime()
            val window = engine.transcribe(samples.copyOfRange(0, 64000), "en")
            val elapsed = (System.nanoTime() - start) / 1_000_000
            android.util.Log.i("LingoTest", "4s English sample processed in $elapsed ms")
            assertTrue("Expected Americans in first four seconds: $window", window.contains("American", true))
            val autoStart = System.nanoTime()
            val auto = engine.transcribe(samples.copyOfRange(0, 64000), "auto")
            val autoMs = (System.nanoTime() - autoStart) / 1_000_000
            android.util.Log.i("LingoTest", "4s Auto sample processed in $autoMs ms")
            assertTrue("Auto lost the speech in the short clip: $auto", auto.contains("American", true))
        }
    }
}
