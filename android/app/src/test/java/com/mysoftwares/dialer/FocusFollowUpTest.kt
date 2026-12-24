package com.mysoftwares.dialer

import com.mysoftwares.dialer.call.FocusMode
import com.mysoftwares.dialer.call.FocusMode.Verdict
import com.mysoftwares.dialer.call.FollowUp
import com.mysoftwares.dialer.call.LoggedCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusFollowUpTest {
    private fun m(h: Int, min: Int = 0) = h * 60 + min

    @Test fun overnightWindowCrossesMidnight() {
        assertTrue(FocusMode.inWindow(m(22), m(7), m(23)))
        assertTrue(FocusMode.inWindow(m(22), m(7), m(3)))
        assertFalse(FocusMode.inWindow(m(22), m(7), m(7)))
        assertFalse(FocusMode.inWindow(m(22), m(7), m(12)))
    }

    @Test fun daytimeWindowAndEmptyWindow() {
        assertTrue(FocusMode.inWindow(m(9), m(17), m(9)))
        assertFalse(FocusMode.inWindow(m(9), m(17), m(17)))
        assertFalse(FocusMode.inWindow(m(8), m(8), m(8)))
    }

    @Test fun manualBeatsSchedule() {
        assertTrue(FocusMode.active(true, false, m(22), m(7), m(12)))
        assertFalse(FocusMode.active(false, false, m(22), m(7), m(23)))
        assertTrue(FocusMode.active(false, true, m(22), m(7), m(23)))
    }

    @Test fun favouritesAlwaysRing() {
        assertEquals(Verdict.RING, FocusMode.verdict(true, true, true, false, false, null, 0))
    }

    @Test fun otherCallersAreSilenced() {
        assertEquals(Verdict.SILENCE, FocusMode.verdict(true, false, true, false, true, null, 0))
        assertEquals(Verdict.SILENCE, FocusMode.verdict(true, false, false, true, true, null, 0))
    }

    @Test fun allSavedContactsOptionLetsContactsRing() {
        assertEquals(Verdict.RING, FocusMode.verdict(true, false, true, true, false, null, 0))
    }

    @Test fun quickSecondCallRings() {
        val t = 1_000_000L
        assertEquals(Verdict.RING, FocusMode.verdict(true, false, false, false, true, t - 60_000, t))
        assertEquals(Verdict.SILENCE, FocusMode.verdict(true, false, false, false, true, t - 4 * 60_000, t))
        assertEquals(Verdict.SILENCE, FocusMode.verdict(true, false, false, false, false, t - 60_000, t))
    }

    @Test fun focusOffAlwaysRings() {
        assertEquals(Verdict.RING, FocusMode.verdict(false, false, false, false, false, null, 0))
    }

    @Test fun numberKeyIgnoresFormat() {
        assertEquals(FocusMode.keyOf("+91 84660 86082"), FocusMode.keyOf("08466086082"))
        assertNull(FocusMode.keyOf(""))
        assertNull(FocusMode.keyOf(null))
    }

    private val now = 100_000_000L
    private fun call(n: String, type: Int, ago: Long) = LoggedCall(n, type, now - ago)

    @Test fun missedCallWithoutCallbackIsPending() {
        val p = FollowUp.pending(listOf(call("+918466086082", 3, 3600_000)), now)
        assertEquals(1, p.size)
        assertEquals(1, p[0].missedCount)
    }

    @Test fun callingBackClearsIt() {
        val calls = listOf(call("+918466086082", 3, 3600_000), call("08466086082", 2, 1800_000))
        assertTrue(FollowUp.pending(calls, now).isEmpty())
    }

    @Test fun anAnsweredCallAfterwardsClearsIt() {
        val calls = listOf(call("111111", 3, 3600_000), call("111111", 1, 600_000))
        assertTrue(FollowUp.pending(calls, now).isEmpty())
    }

    @Test fun anEarlierCallbackDoesNotClearALaterMiss() {
        val calls = listOf(call("111111", 2, 7200_000), call("111111", 3, 600_000))
        assertEquals(1, FollowUp.pending(calls, now).size)
    }

    @Test fun oldMissesAndPrivateNumbersAreIgnored() {
        val calls = listOf(call("111111", 3, 3 * 24 * 3600_000L), call("", 3, 1000))
        assertTrue(FollowUp.pending(calls, now).isEmpty())
    }

    @Test fun newestMissFirstAndCounted() {
        val calls = listOf(call("111111", 3, 5000_000), call("111111", 3, 4000_000), call("222222", 3, 1000_000))
        val p = FollowUp.pending(calls, now)
        assertEquals(listOf("222222", "111111"), p.map { it.number })
        assertEquals(2, p[1].missedCount)
    }
}

class FocusTimingTest {
    @Test fun timedFocusNowRunsOut() {
        assertTrue(FocusMode.manualOn(true, 0L, 5_000L))
        assertTrue(FocusMode.manualOn(true, 10_000L, 5_000L))
        assertFalse(FocusMode.manualOn(true, 10_000L, 10_000L))
        assertFalse(FocusMode.manualOn(false, 0L, 5_000L))
    }

    @Test fun oldSilencedCallersAreForgotten() {
        val now = 10 * FocusMode.DAY_MS
        val gone = FocusMode.expired(mapOf("old" to now - 2 * FocusMode.DAY_MS, "fresh" to now - 1000), now)
        assertEquals(listOf("old"), gone)
    }
}
