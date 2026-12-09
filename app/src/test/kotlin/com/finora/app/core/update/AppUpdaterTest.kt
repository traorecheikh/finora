package com.finora.app.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    private fun release(tag: String, url: String = "https://github.com/traorecheikh/finora/releases/download/$tag/finora-$tag.apk") = """
        {"tag_name":"$tag","draft":false,"prerelease":false,"body":"Notes $tag",
         "assets":[{"name":"notes.txt","browser_download_url":"https://github.com/x"},
                   {"name":"finora-$tag.apk","browser_download_url":"$url","size":1234,"digest":"sha256:abc123"}]}
    """.trimIndent()

    @Test fun `newer release is offered with its apk and digest`() {
        val r = AppUpdater.parseLatest(release("v1.2.0"), "1.1.9")!!
        assertEquals("1.2.0", r.version)
        assertEquals("abc123", r.sha256)
        assertEquals(1234L, r.sizeBytes)
        assertTrue(r.apkUrl.endsWith("finora-v1.2.0.apk"))
    }

    @Test fun `same or older release is ignored`() {
        assertNull(AppUpdater.parseLatest(release("v1.2.0"), "1.2.0"))
        assertNull(AppUpdater.parseLatest(release("v1.1.0"), "1.2.0"))
    }

    @Test fun `apk hosted outside the repository is refused`() {
        assertNull(AppUpdater.parseLatest(release("v9.0.0", url = "https://evil.example/finora.apk"), "1.0.0"))
    }

    @Test fun `versions compare numerically`() {
        assertTrue(AppUpdater.compareVersions("1.10.0", "1.9.3") > 0)
        assertEquals(0, AppUpdater.compareVersions("1.2", "1.2.0"))
        assertTrue(AppUpdater.compareVersions("2.0.0-beta", "1.9") > 0)
    }
}
