package dev.lingooverlay

import org.junit.Assert.*
import org.junit.Test

class CaptionPipelineTest {
    private val pipeline = CaptionPipeline()
    private fun feed(seconds: Int, value: Int) {
        repeat(seconds * 10) { pipeline.accept(ShortArray(1600) { value.toShort() }, 1600) }
    }

    @Test fun silenceAndLowNoiseProduceNoInference() {
        feed(4, 0)
        feed(3, 15)
        assertNull(pipeline.pending.poll())
    }

    @Test fun overlapKeepsTheLastSecondEvenWithPartialReads() {
        feed(3, 8192)
        val block = ShortArray(16001) { -16384 }
        pipeline.accept(block, 15999)
        assertNull(pipeline.pending.poll())
        pipeline.accept(block, 1)
        val first = pipeline.pending.remove()
        assertEquals(64000, first.samples.size)
        assertEquals(0.25f, first.samples.first(), 0f)
        feed(3, 16384)
        val next = pipeline.pending.remove()
        assertEquals(-0.5f, next.samples[15999], 0f)
        assertEquals(0.5f, next.samples[16000], 0f)
    }

    @Test fun fullQueueReplacesOldWork() {
        feed(4, 1000)
        feed(3, 2000)
        feed(3, 3000)
        assertEquals(10L * 16000, pipeline.pending.remove().endSample)
        assertTrue(pipeline.pending.isEmpty())
    }

    @Test fun overlapAloneDoesNotRetriggerSpeech() {
        feed(4, 1000)
        pipeline.pending.remove()
        feed(3, 0)
        assertTrue(pipeline.pending.isEmpty())
    }

    @Test fun punctuationAndCaseDoNotDuplicateAdjacentWords() {
        val captions = Captions()
        assertEquals("Wait lang muna!", captions.next(" Wait  lang muna! ", 64000))
        assertEquals("José, okay?", captions.next("Lang muna, José, okay?", 112000))
        assertEquals("", captions.next("José, okay?", 160000))
    }

    @Test fun repetitionAfterSilenceIsPreserved() {
        val captions = Captions()
        captions.next("Tara na", 64000)
        assertEquals("Tara na", captions.next("Tara na", 160000))
    }

    @Test fun oneCommonWordDoesNotEraseNewSpeech() {
        val captions = Captions()
        captions.next("Say it", 64000)
        assertEquals("It works", captions.next("It works", 112000))
        assertEquals("", captions.next("  ", 160000))
    }
}
