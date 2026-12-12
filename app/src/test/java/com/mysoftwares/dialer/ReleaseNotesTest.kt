package com.mysoftwares.dialer

import com.mysoftwares.dialer.diag.CrashLog
import com.mysoftwares.dialer.update.ReleaseNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesTest {
    @Test
    fun cleansGeneratedGithubNotes() {
        val body = """
            ## What's Changed
            * Add blocked numbers by @alice in https://github.com/x/y/pull/12
            * **Fix** crash on `dial` by @bob in https://github.com/x/y/pull/13

            **Full Changelog**: https://github.com/x/y/compare/v1.0.3...v1.0.4
        """.trimIndent()
        assertEquals(
            "What's Changed\n\u2022 Add blocked numbers\n\u2022 Fix crash on dial",
            ReleaseNotes.clean(body),
        )
    }

    @Test
    fun keepsPlainTextAndHandlesEmpty() {
        assertEquals("", ReleaseNotes.clean(""))
        assertEquals("Faster start-up", ReleaseNotes.clean("Faster start-up"))
    }

    @Test
    fun stripsMarkdownLinks() {
        assertEquals("See the guide", ReleaseNotes.clean("See [the guide](https://example.com/g)"))
    }

    @Test
    fun crashLogHasHeaderAndTrace() {
        val text = CrashLog.format("1.0.5", 34, "Acme X1", 0L, "main", IllegalStateException("boom"))
        assertTrue(text.startsWith("Dialer 1.0.5 | Android API 34 | Acme X1"))
        assertTrue(text.contains("1970-01-01 00:00:00 UTC"))
        assertTrue(text.contains("IllegalStateException: boom"))
        assertFalse(text.contains("null"))
    }
}
