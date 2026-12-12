package com.mysoftwares.dialer

import org.junit.Assert.*
import org.junit.Test

class DialUtilsTest {
    @Test fun t9() = assertEquals("2665533", DialUtils.nameToT9("Ann Lee"))
    @Test fun digitsOnlyKeepsPlus() = assertEquals("+911234", DialUtils.digitsOnly("+91 (12) 34"))
    @Test fun matchesByNumber() = assertTrue(DialUtils.matches("123", "Bob", "+91 98123 456"))
    @Test fun matchesByName() = assertTrue(DialUtils.matches("266", "Ann Lee", "999"))
    @Test fun emptyQueryMatchesNothing() = assertFalse(DialUtils.matches("", "Ann", "123"))
}
