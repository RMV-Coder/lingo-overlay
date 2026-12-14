package dev.lingooverlay

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.*
import org.junit.Test

class LiveSessionTest {
    @Test fun expiredWindowsCannotReplaceTheIdleState() {
        var clock = 1000L
        val pipeline = CaptionPipeline { clock }
        pipeline.accept(ShortArray(64000) { 3200 }, 64000)
        val job = pipeline.pending.remove()
        assertTrue(job.fresh(clock))
        clock += 8001
        assertFalse(job.fresh(clock))
    }

    @Test fun fastRestartWaitsForOldDecoderToClose() {
        val started = CountDownLatch(1)
        val entered = CountDownLatch(1)
        lateinit var restart: Thread
        DecoderGate.runExclusive {
            restart = thread {
                started.countDown()
                DecoderGate.runExclusive { entered.countDown() }
            }
            assertTrue(started.await(2, TimeUnit.SECONDS))
            assertFalse(entered.await(100, TimeUnit.MILLISECONDS))
        }
        assertTrue(entered.await(2, TimeUnit.SECONDS))
        restart.join(2000)
    }

    @Test fun aSilentSharedSecondPreservesRepeatedDialogue() {
        val pipeline = CaptionPipeline()
        val captions = Captions()
        pipeline.accept(ShortArray(16000) { 3000 }, 16000)
        pipeline.accept(ShortArray(48000), 48000)
        val first = pipeline.pending.remove()
        captions.next("Tara na", first.endSample, first.sharedAudio)
        pipeline.accept(ShortArray(48000) { 3000 }, 48000)
        val next = pipeline.pending.remove()
        assertEquals("Tara na", captions.next("Tara na", next.endSample, next.sharedAudio))
    }
}
