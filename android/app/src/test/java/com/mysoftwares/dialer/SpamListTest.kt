package com.mysoftwares.dialer

import com.mysoftwares.dialer.data.SpamList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamListTest {
    @Test fun parsesNumbersAndPrefixes() {
        val (exact, prefixes) = SpamList.parse("# comment\n\n+91 98765 43210\n09876500000\n140*\n12\nabc\n")
        assertEquals(setOf("9876543210", "9876500000"), exact)
        assertEquals(listOf("140"), prefixes)
    }

    @Test fun keyIgnoresCountryCodeAndFormatting() {
        assertEquals("9876543210", SpamList.key("+91 98765-43210"))
        assertEquals("9876543210", SpamList.key("0091 9876543210"))
        assertTrue(SpamList.key("+14085551234") == "14085551234")
    }
}
