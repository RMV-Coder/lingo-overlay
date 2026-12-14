package dev.lingooverlay

import org.junit.Assert.*
import org.junit.Test

class SessionTest {
    @Test fun overlayComesBeforeAudioOrScreenSharing() {
        assertEquals(Step.OVERLAY, nextStep(false, false, true))
        assertEquals(Step.AUDIO, nextStep(true, false, true))
        assertEquals(Step.NOTIFICATIONS, nextStep(true, true, true))
        assertEquals(Step.SHARE, nextStep(true, true, false))
    }

    @Test fun onlyNotificationDenialIsOptional() {
        assertFalse(canContinue(Step.AUDIO, false))
        assertFalse(canContinue(Step.OVERLAY, false))
        assertFalse(canContinue(Step.SHARE, false))
        assertTrue(canContinue(Step.NOTIFICATIONS, false))
        assertTrue(canContinue(Step.SHARE, true))
    }

    @Test fun rotationKeepsDraggedOverlayInBounds() {
        assertEquals(420, clampOffset(1500, 540, 120))
        assertEquals(0, clampOffset(-50, 540, 120))
        assertEquals(0, clampOffset(500, 100, 110))
        assertEquals(40, clampOffset(40, 540, 120))
    }

    @Test fun quietPlaybackClearsTextBeforeShowingAnAudioHint() {
        assertEquals("", idleText(6000))
        assertTrue(idleText(12000).contains("audio"))
        assertTrue(idleText(14000).contains("audio"))
        assertEquals("", idleText(18000))
    }
}
