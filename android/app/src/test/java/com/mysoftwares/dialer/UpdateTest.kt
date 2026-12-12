package com.mysoftwares.dialer

import com.mysoftwares.dialer.update.UpdateManager
import com.mysoftwares.dialer.update.Versions
import org.junit.Assert.*
import org.junit.Test

class VersionsTest {
    @Test fun numericNotLexicographic() = assertTrue(Versions.compare("v1.10.0", "1.9.3") > 0)
    @Test fun equalIgnoresPrefix() = assertEquals(0, Versions.compare("v1.2.3", "1.2.3"))
    @Test fun missingPartsAreZero() = assertEquals(0, Versions.compare("1.2", "1.2.0"))
    @Test fun suffixIgnored() = assertEquals(0, Versions.compare("1.2.3-debug", "1.2.3"))
    @Test fun older() = assertTrue(Versions.compare("0.9.9", "1.0.0") < 0)
}

class ParseReleaseTest {
    private fun release(tag: String, extra: String = "") = """
        {"tag_name":"$tag","body":"notes","draft":false,"prerelease":false,$extra
         "assets":[
          {"name":"Dialer-1.1.0.apk","size":1234,"browser_download_url":"https://x/Dialer-1.1.0.apk"},
          {"name":"Dialer-1.1.0.apk.sha256","size":80,"browser_download_url":"https://x/Dialer-1.1.0.apk.sha256"}]}
    """.trimIndent()

    @Test fun newerReleaseIsReturned() {
        val info = UpdateManager.parseRelease(release("v1.1.0"), "1.0.0-debug")!!
        assertEquals("1.1.0", info.version)
        assertEquals("https://x/Dialer-1.1.0.apk", info.apkUrl)
        assertEquals("https://x/Dialer-1.1.0.apk.sha256", info.sha256Url)
    }

    @Test fun sameVersionIsNotAnUpdate() = assertNull(UpdateManager.parseRelease(release("v1.1.0"), "1.1.0"))

    @Test fun releaseWithoutApkIsIgnored() {
        val json = """{"tag_name":"v2.0.0","assets":[{"name":"notes.txt","browser_download_url":"https://x"}]}"""
        assertNull(UpdateManager.parseRelease(json, "1.0.0"))
    }

    @Test fun prereleaseIsIgnored() {
        val json = release("v2.0.0").replace("\"prerelease\":false", "\"prerelease\":true")
        assertNull(UpdateManager.parseRelease(json, "1.0.0"))
    }
}
