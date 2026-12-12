package com.mysoftwares.dialer

import com.mysoftwares.dialer.data.CallEntry
import com.mysoftwares.dialer.data.CallExport
import com.mysoftwares.dialer.data.DateBuckets
import com.mysoftwares.dialer.data.DayBucket
import com.mysoftwares.dialer.recording.RecordingRetention
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class Round3Test {
    private val utc = TimeZone.getTimeZone("UTC")
    private fun at(y: Int, m: Int, d: Int, h: Int) =
        Calendar.getInstance(utc).apply { clear(); set(y, m, d, h, 0, 0) }.timeInMillis

    @Test fun bucketsByDay() {
        val now = at(2025, Calendar.MARCH, 10, 15)
        assertEquals(DayBucket.TODAY, DateBuckets.bucket(at(2025, Calendar.MARCH, 10, 1), now, utc))
        assertEquals(DayBucket.YESTERDAY, DateBuckets.bucket(at(2025, Calendar.MARCH, 9, 23), now, utc))
        assertEquals(DayBucket.EARLIER, DateBuckets.bucket(at(2025, Calendar.MARCH, 8, 23), now, utc))
    }

    @Test fun bucketsAcrossMonthBoundary() {
        val now = at(2025, Calendar.MARCH, 1, 9)
        assertEquals(DayBucket.YESTERDAY, DateBuckets.bucket(at(2025, Calendar.FEBRUARY, 28, 20), now, utc))
    }

    @Test fun csvQuotesAndTypes() {
        val calls = listOf(
            CallEntry(1, "+911234", "Doe, John", 1, 0L, 42),
            CallEntry(2, "=SUM(A1)", null, 3, 0L, 0),
        )
        val csv = CallExport.toCsv(calls, { it.name }, utc).lines()
        assertEquals("Number,Name,Type,Date,Duration (seconds)", csv[0])
        assertEquals("+911234,\"Doe, John\",Incoming,1970-01-01 00:00:00,42", csv[1])
        assertTrue(csv[2].startsWith("'=SUM(A1),,Missed,"))
    }

    @Test fun retention() {
        val day = 86_400_000L
        assertFalse(RecordingRetention.isExpired(0, 100 * day, 0))
        assertTrue(RecordingRetention.isExpired(0, 31 * day, 30))
        assertFalse(RecordingRetention.isExpired(2 * day, 31 * day, 30))
    }
}
