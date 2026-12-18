package com.shibma.launcher.feature.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShibmaStoreCatalogTest {

    @Test
    fun parsesJsonRepositoryAndFiltersByDeviceCompat() {
        val json = """
            {
              "apps": [
                {
                  "id": "demo-tv",
                  "name": "Demo TV Player",
                  "packageName": "org.demo.tv",
                  "versionName": "2.1.0",
                  "versionCode": 21,
                  "sizeMb": 9.4,
                  "minSdk": 24,
                  "abis": ["armeabi-v7a"],
                  "category": "MEDIA_PLAYERS",
                  "tvCompatible": true,
                  "remoteFriendly": true,
                  "lightweight": true,
                  "githubRepo": "owner/demo",
                  "assetHint": "geckoExcluded",
                  "downloadUrl": "https://example.com/demo.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = ShibmaStoreCatalogue.parseJsonCatalog(json, "TestRepo")
        assertEquals(1, parsed.size)
        val app = parsed.first()
        assertEquals("owner/demo", app.githubRepo)
        assertEquals("geckoExcluded", app.assetHint)
        assertTrue(app.isCompatibleWithDevice(deviceSdk = 25, deviceAbis = arrayOf("armeabi-v7a")))
        assertFalse(app.isCompatibleWithDevice(deviceSdk = 25, deviceAbis = arrayOf("x86_64")))
    }

    @Test
    fun mergesCatalogLayersByPackageNamePreferringRemote() {
        val builtIn = listOf(
            StoreAppListing(
                id = "caro-old",
                name = "CARO TV Remote",
                packageName = "com.uistb.remote",
                versionName = "1.2.0",
                versionCode = 3L,
                sizeMb = 6.2f,
                minSdk = 24,
                supportedAbis = listOf("universal"),
                category = StoreCategory.REMOTE_TOOLS,
                tvCompatible = false,
                remoteFriendly = true,
                lightweight = true,
                openSource = true,
                summary = "Old",
                sourceLabel = "Built-in"
            )
        )
        val remote = listOf(
            builtIn.first().copy(id = "caro-new", versionName = "1.4.0", versionCode = 5L, summary = "Updated"),
            builtIn.first().copy(id = "smarttube", name = "SmartTube", packageName = "com.teamsmart.videomanager.tv")
        )

        val merged = ShibmaStoreCatalogue.mergeListings(builtIn, remote)
        assertEquals(2, merged.size)
        val caro = merged.first { it.packageName == "com.uistb.remote" }
        assertEquals("1.4.0", caro.versionName)
        assertEquals(5L, caro.versionCode)
    }

    @Test
    fun selectsBestGithubApkForArm32AndAssetHints() {
        val smartTubeJson = """
            {
              "tag_name": "32.99s",
              "assets": [
                {"name": "SmartTube_stable_32.99_arm64-v8a.apk", "browser_download_url": "https://example.com/arm64.apk", "size": 1000000},
                {"name": "SmartTube_stable_32.99_armeabi-v7a.apk", "browser_download_url": "https://example.com/arm32.apk", "size": 900000},
                {"name": "SmartTube_stable_32.99_x86.apk", "browser_download_url": "https://example.com/x86.apk", "size": 1100000},
                {"name": "SmartTube_stable_32.99_universal.apk", "browser_download_url": "https://example.com/univ.apk", "size": 1500000}
              ]
            }
        """.trimIndent()
        val picked = ShibmaStoreCatalogue.parseLatestGithubApkJson(smartTubeJson, arrayOf("armeabi-v7a"))
        assertNotNull(picked)
        assertEquals("SmartTube_stable_32.99_armeabi-v7a.apk", picked?.assetName)

        val localSendJson = """
            {
              "tag_name": "v1.19.1",
              "assets": [
                {"name": "LocalSend-1.19.1-android-arm64v8.apk", "browser_download_url": "https://example.com/ls64.apk", "size": 10},
                {"name": "LocalSend-1.19.1-android-arm32v7.apk", "browser_download_url": "https://example.com/ls32.apk", "size": 10},
                {"name": "LocalSend-1.19.1-android-google-play.apk", "browser_download_url": "https://example.com/lsgp.apk", "size": 10}
              ]
            }
        """.trimIndent()
        assertEquals(
            "LocalSend-1.19.1-android-arm32v7.apk",
            ShibmaStoreCatalogue.parseLatestGithubApkJson(localSendJson, arrayOf("armeabi-v7a"))?.assetName
        )

        val tvBroJson = """
            {
              "tag_name": "v3.2.0",
              "assets": [
                {"name": "tvbro-3.2.0-generic-geckoIncluded-armeabi-v7a.apk", "browser_download_url": "https://example.com/gecko.apk", "size": 10},
                {"name": "tvbro-3.2.0-generic-geckoExcluded.apk", "browser_download_url": "https://example.com/lite.apk", "size": 10}
              ]
            }
        """.trimIndent()
        assertEquals(
            "tvbro-3.2.0-generic-geckoExcluded.apk",
            ShibmaStoreCatalogue.parseLatestGithubApkJson(tvBroJson, arrayOf("armeabi-v7a"), assetHint = "geckoExcluded")?.assetName
        )

        val justPlayerJson = """
            {
              "tag_name": "v0.220",
              "assets": [
                {"name": "Just.Player.v0.220-legacy.apk", "browser_download_url": "https://example.com/leg.apk", "size": 10},
                {"name": "Just.Player.v0.220.apk", "browser_download_url": "https://example.com/std.apk", "size": 10}
              ]
            }
        """.trimIndent()
        assertEquals(
            "Just.Player.v0.220.apk",
            ShibmaStoreCatalogue.parseLatestGithubApkJson(justPlayerJson, arrayOf("armeabi-v7a"))?.assetName
        )
    }
}
