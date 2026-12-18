package com.shibma.launcher.feature.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
                  "downloadUrl": "https://example.com/demo.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = ShibmaStoreCatalogue.parseJsonCatalog(json, "TestRepo")
        assertEquals(1, parsed.size)
        val app = parsed.first()
        assertTrue(app.isCompatibleWithDevice(deviceSdk = 25, deviceAbis = arrayOf("armeabi-v7a")))
        assertFalse(app.isCompatibleWithDevice(deviceSdk = 25, deviceAbis = arrayOf("x86_64")))
    }
}
