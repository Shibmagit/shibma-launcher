package com.shibma.launcher.core.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfUpdateCheckerTest {

    @Test
    fun comparesSemanticVersionsAccurately() {
        assertTrue(SelfUpdateChecker.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(SelfUpdateChecker.isNewerVersion("v1.2.0", "1.0.9"))
        assertFalse(SelfUpdateChecker.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(SelfUpdateChecker.isNewerVersion("v0.9.5", "1.0.0"))
    }

    @Test
    fun parsesGithubReleaseJsonAssetUrl() {
        val sample = """
            {
              "tag_name": "v1.1.0",
              "html_url": "https://github.com/Shibmagit/shibma-launcher/releases/tag/v1.1.0",
              "body": "Performance improvements",
              "assets": [
                {
                  "name": "Shibma-Launcher.apk",
                  "browser_download_url": "https://github.com/Shibmagit/shibma-launcher/releases/download/v1.1.0/Shibma-Launcher.apk"
                }
              ]
            }
        """.trimIndent()
        val rel = SelfUpdateChecker.parseReleaseJson(sample, "1.0.0")
        assertNotNull(rel)
        assertEquals("v1.1.0", rel!!.latestTag)
        assertTrue(rel.isNewer)
        assertEquals(
            "https://github.com/Shibmagit/shibma-launcher/releases/download/v1.1.0/Shibma-Launcher.apk",
            rel.apkDownloadUrl
        )
    }
}
