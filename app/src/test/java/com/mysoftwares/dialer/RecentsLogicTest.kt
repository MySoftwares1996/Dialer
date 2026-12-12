package com.mysoftwares.dialer

import android.content.pm.PackageInstaller
import com.mysoftwares.dialer.data.CallEntry
import com.mysoftwares.dialer.data.groupCalls
import com.mysoftwares.dialer.update.InstallFailure
import org.junit.Assert.*
import org.junit.Test

class RecentsLogicTest {
    private fun call(id: Long, number: String) = CallEntry(id, number, null, 1, id, 0)
    private val same: (String, String) -> Boolean = { a, b -> a == b }

    @Test fun consecutiveCallsFromOneNumberAreGrouped() {
        val g = groupCalls(listOf(call(1, "111"), call(2, "111"), call(3, "222"), call(4, "111")), same)
        assertEquals(listOf(2, 1, 1), g.map { it.count })
    }

    @Test fun privateCallersAreNeverMerged() {
        val g = groupCalls(listOf(call(1, ""), call(2, ""), call(3, "")), same)
        assertEquals(3, g.size)
    }

    @Test fun privateCallBreaksAGroup() {
        val g = groupCalls(listOf(call(1, "111"), call(2, ""), call(3, "111")), same)
        assertEquals(3, g.size)
    }
}

class InstallFailureTest {
    @Test fun storage() = assertTrue(InstallFailure.message(PackageInstaller.STATUS_FAILURE_STORAGE, null).contains("storage"))
    @Test fun conflictMentionsSigningKey() = assertTrue(InstallFailure.message(PackageInstaller.STATUS_FAILURE_CONFLICT, null).contains("key"))
    @Test fun unknownFallsBackToRawMessage() = assertEquals("boom", InstallFailure.message(99, "boom"))
    @Test fun unknownWithoutMessageShowsCode() = assertTrue(InstallFailure.message(99, null).contains("99"))
}
