package com.mysoftwares.dialer

import com.mysoftwares.dialer.recording.RecordingRetention
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RetentionTest {
    private val day = 86_400_000L

    @Test fun neverKeepsForever() = assertFalse(RecordingRetention.isExpired(0, 100 * day, 0))
    @Test fun oldRecordingExpires() = assertTrue(RecordingRetention.isExpired(0, 31 * day, 30))
    @Test fun recentRecordingStays() = assertFalse(RecordingRetention.isExpired(2 * day, 31 * day, 30))
}
