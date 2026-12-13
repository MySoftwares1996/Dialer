package com.mysoftwares.dialer

import com.mysoftwares.dialer.data.SpamFilter
import com.mysoftwares.dialer.data.SpamFilter.Kind
import org.junit.Assert.assertEquals
import org.junit.Test

class SpamFilterTest {
    @Test fun telemarketerSeriesIsPromo() {
        listOf("1409876543", "+911409876543", "01409876543", "0091 140 9876543", "+91 140-987-6543").forEach {
            assertEquals(it, Kind.PROMO, SpamFilter.kindOf(it))
        }
    }

    @Test fun normalNumbersAreLeftAlone() {
        listOf("9876543210", "+919876543210", "1600123456", "08012345678", "100", "", null, "+14085551234").forEach {
            assertEquals(it, Kind.NONE, SpamFilter.kindOf(it))
        }
    }
}
