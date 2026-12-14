package dev.lingooverlay

import java.util.concurrent.ArrayBlockingQueue

data class AudioWindow(
    val samples: FloatArray,
    val endSample: Long,
    val sharedAudio: Boolean,
    val capturedMs: Long
) {
    fun fresh(nowMs: Long) = nowMs - capturedMs in 0L..8000L
}

class CaptionPipeline(private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    // Only the recorder writes, only the inference worker consumes.
    val pending = ArrayBlockingQueue<AudioWindow>(1)
    private val buffer = FloatArray(4 * RATE)
    private var position = 0
    private var total = 0L
    private var power = 0.0
    private var activeFrames = 0
    private var tailFrames = 0
    private var sharedAudio = false

    fun accept(pcm: ShortArray, count: Int) {
        require(count in 0..pcm.size)
        for (i in 0 until count) {
            val sample = pcm[i].toInt()
            buffer[position++] = sample / 32768f
            total++
            power += (sample * sample).toDouble()
            // Compare energy in 20 ms frames to avoid triggering on one click.
            if (position % 320 == 0) {
                if (power >= 320 * 100 * 100) {
                    activeFrames++
                    if (position > STEP) tailFrames++
                }
                power = 0.0
            }
            if (position == buffer.size) flush()
        }
    }

    private fun flush() {
        if (activeFrames >= 6) {
            val window = AudioWindow(buffer.copyOf(), total, sharedAudio, clock())
            if (!pending.offer(window)) {
                pending.poll()
                pending.offer(window)
            }
        }
        buffer.copyInto(buffer, 0, buffer.size - RATE)
        position = RATE
        activeFrames = 0
        sharedAudio = tailFrames >= 6
        tailFrames = 0
    }

    companion object {
        const val RATE = 16000
        const val STEP = 3L * RATE
    }
}

class Captions {
    private var previous = emptyList<String>()
    private var lastEnd = 0L

    fun next(raw: String, endSample: Long, sharedAudio: Boolean = true): String {
        val words = raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val keys = words.map { word -> word.trim { !it.isLetterOrDigit() }.lowercase() }
        val overlap = if (sharedAudio && endSample - lastEnd == CaptionPipeline.STEP) {
            val limit = minOf(keys.size, previous.size)
            (limit downTo 1).firstOrNull { n ->
                (n >= 2 || keys.size == 1) && previous.takeLast(n) == keys.take(n)
            } ?: 0
        } else 0
        previous = keys
        lastEnd = endSample
        return words.drop(overlap).joinToString(" ")
    }
}
