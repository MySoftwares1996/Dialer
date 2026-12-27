package com.mysoftwares.dialer

import com.mysoftwares.dialer.call.CallExtrasLogic as L
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallExtrasTest {
    @Test fun repliesAreTrimmedCappedAndFallBackToDefaults() {
        assertEquals(L.DEFAULT_REPLIES, L.parseReplies(null))
        assertEquals(L.DEFAULT_REPLIES, L.parseReplies(" \n\n "))
        assertEquals(listOf("Hi", "Bye"), L.parseReplies("  Hi \n\nBye"))
        assertEquals(L.MAX_REPLIES, L.parseReplies((1..20).joinToString("\n") { "r$it" }).size)
        assertEquals(L.MAX_REPLY_LENGTH, L.parseReplies("x".repeat(500)).first().length)
    }

    @Test fun announcementUsesNameOrSpokenDigits() {
        assertEquals("Call from Ravi", L.announceText("Ravi", "+91 98765 43210"))
        assertEquals("Call from 9 8 7 6 5", L.announceText(null, "98765"))
        assertEquals("Call from a private number", L.announceText(null, ""))
        assertEquals("Call from a private number", L.announceText("  ", "abc"))
    }

    @Test fun announceModes() {
        assertFalse(L.shouldAnnounce(0, true))
        assertTrue(L.shouldAnnounce(1, true))
        assertFalse(L.shouldAnnounce(1, false))
        assertTrue(L.shouldAnnounce(2, false))
    }

    @Test fun autoAnswerNeedsADelayAndHeadphones() {
        assertFalse(L.shouldAutoAnswer(0, true))
        assertFalse(L.shouldAutoAnswer(5, false))
        assertTrue(L.shouldAutoAnswer(5, true))
    }

    @Test fun headsetTypes() {
        assertTrue(L.isHeadsetType(8)) // bluetooth a2dp
        assertTrue(L.isHeadsetType(3)) // wired headset
        assertFalse(L.isHeadsetType(2)) // built-in speaker
        assertFalse(L.isHeadsetType(1)) // earpiece
    }

    @Test fun overlayOnlyWhenUsingThePhone() {
        assertTrue(L.popupWanted(true, true, false, false, true))
        assertFalse(L.popupWanted(false, true, false, false, true)) // switched off
        assertFalse(L.popupWanted(true, false, false, false, true)) // no permission
        assertFalse(L.popupWanted(true, true, true, false, true)) // call screen already showing
        assertFalse(L.popupWanted(true, true, false, true, true)) // locked
        assertFalse(L.popupWanted(true, true, false, false, false)) // screen off
        assertTrue(L.pillWanted(true, true, false, false, true))
        assertFalse(L.pillWanted(true, true, true, false, true))
    }
}
