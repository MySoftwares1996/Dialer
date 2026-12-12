package com.mysoftwares.dialer

import com.mysoftwares.dialer.call.EndedLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EndedLogicTest {
    @Test fun connectedCallShowsSummary() =
        assertTrue(EndedLogic.shouldShow(true, 1_000, false, 100_000, 0))

    @Test fun neverConnectedCallDoesNot() =
        assertFalse(EndedLogic.shouldShow(true, 0, false, 100_000, 0))

    @Test fun otherLiveCallSuppresses() =
        assertFalse(EndedLogic.shouldShow(true, 1_000, true, 100_000, 0))

    @Test fun conferenceLegsRightAfterAreIgnored() {
        assertTrue(EndedLogic.shouldShow(true, 1_000, false, 100_000, 0))
        assertFalse(EndedLogic.shouldShow(true, 1_000, false, 100_500, 100_000))
        assertTrue(EndedLogic.shouldShow(true, 1_000, false, 110_000, 100_000))
    }

    @Test fun childLegIsNotTopLevel() =
        assertFalse(EndedLogic.shouldShow(false, 1_000, false, 100_000, 0))

    @Test fun durationNeverNegative() {
        assertEquals(42, EndedLogic.durationSec(0, 42_000))
        assertEquals(0, EndedLogic.durationSec(50_000, 42_000))
    }
}
