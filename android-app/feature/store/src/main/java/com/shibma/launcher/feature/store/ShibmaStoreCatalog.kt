package com.shibma.launcher.feature.store

import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

enum class StoreCategory(val title: String) {
    ALL("All"),
    UPDATES("Updates"),
    FAVOURITES("Favourites"),
    ENTERTAINMENT("Entertainment"),
    STREAMING("Streaming"),
    MEDIA_PLAYERS("Media Players"),
    BROWSERS("Browsers"),
    GAMES("Games"),
    UTILITIES("TV Utilities"),
    FILE_MANAGERS("File Managers"),
    MUSIC("Music"),
    PRODUCTIVITY("Productivity"),
    REMOTE_TOOLS("Remote Tools")
}

data class StoreAppListing(
    val id: String,
    val name: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val sizeMb: Float,
    val minSdk: Int,
    val supportedAbis: List<String>,
    val category: StoreCategory,
    val tvCompatible: Boolean,
    val remoteFriendly: Boolean,
    val lightweight: Boolean,
    val openSource: Boolean,
    val summary: String,
    val sourceLabel: String,
    val downloadUrl: String? = null,
    val expectedSha256: String? = null
) {
    fun isCompatibleWithDevice(
        deviceSdk: Int = Build.VERSION.SDK_INT,
        deviceAbis: Array<String> = Build.SUPPORTED_ABIS
    ): Boolean {
        if (deviceSdk < minSdk) return false
        return supportedAbis.any { abi -> abi == "universal" || deviceAbis.contains(abi) }
    }
}

object ShibmaStoreCatalogue {

    val DEFAULT_LISTINGS = listOf(
        StoreAppListing(
            id = "caro-tv-remote",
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
            summary = "Companion remote app for phone (Wi-Fi ADB, Bluetooth HID, IR, 2D Touchpad & Voice).",
            sourceLabel = "GitHub (Shibmagit/caro-tv-remote)",
            downloadUrl = "https://github.com/Shibmagit/caro-tv-remote/releases/latest/download/CARO-TV-Remote.apk"
        ),
        StoreAppListing(
            id = "smarttube-stable",
            name = "SmartTube",
            packageName = "com.teamsmart.videomanager.tv",
            versionName = "Release Index",
            versionCode = 1L,
            sizeMb = 18.0f,
            minSdk = 19,
            supportedAbis = listOf("armeabi-v7a", "arm64-v8a"),
            category = StoreCategory.STREAMING,
            tvCompatible = true,
            remoteFriendly = true,
            lightweight = true,
            openSource = true,
            summary = "D-pad friendly open-source video client tuned cleanly for Android 7.1.2 1 GB RAM TV boxes.",
            sourceLabel = "GitHub Open Source",
            downloadUrl = "https://github.com/yuliskov/SmartTube/releases/latest"
        ),
        StoreAppListing(
            id = "nova-video-player",
            name = "Nova Video Player",
            packageName = "org.courville.nova",
            versionName = "GitHub Release",
            versionCode = 1L,
            sizeMb = 24.0f,
            minSdk = 21,
            supportedAbis = listOf("armeabi-v7a", "arm64-v8a"),
            category = StoreCategory.MEDIA_PLAYERS,
            tvCompatible = true,
            remoteFriendly = true,
            lightweight = true,
            openSource = true,
            summary = "Open-source SMB/USB/local media player supporting Android TV Leanback & hardware decoding.",
            sourceLabel = "GitHub Open Source",
            downloadUrl = "https://github.com/nova-video-player/aos-AVP/releases/latest"
        ),
        StoreAppListing(
            id = "fdroid-basic",
            name = "F-Droid",
            packageName = "org.fdroid.fdroid",
            versionName = "Official APK",
            versionCode = 1L,
            sizeMb = 10.5f,
            minSdk = 23,
            supportedAbis = listOf("universal"),
            category = StoreCategory.UTILITIES,
            tvCompatible = false,
            remoteFriendly = true,
            lightweight = true,
            openSource = true,
            summary = "Verified open-source Android software catalogue (direct official HTTPS APK).",
            sourceLabel = "F-Droid.org",
            downloadUrl = "https://f-droid.org/F-Droid.apk"
        ),
        StoreAppListing(
            id = "shibma-launcher",
            name = "Shibma Launcher",
            packageName = "com.shibma.launcher",
            versionName = "1.6.0",
            versionCode = 8L,
            sizeMb = 4.6f,
            minSdk = 24,
            supportedAbis = listOf("universal"),
            category = StoreCategory.UTILITIES,
            tvCompatible = true,
            remoteFriendly = true,
            lightweight = true,
            openSource = true,
            summary = "Lightweight Liquid Glass launcher built for Android 7.1.2+ / 1 GB RAM TV boxes.",
            sourceLabel = "GitHub (Shibmagit/shibma-launcher)",
            downloadUrl = "https://github.com/Shibmagit/shibma-launcher/releases/latest/download/Shibma-Launcher.apk"
        )
    )

    fun fetchJsonRepo(repoUrl: String): List<StoreAppListing> {
        val conn = (URL(repoUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6000
            readTimeout = 8000
            setRequestProperty("Accept", "application/json")
        }
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        return parseJsonCatalog(body, repoUrl)
    }

    fun parseJsonCatalog(jsonText: String, repoLabel: String): List<StoreAppListing> {
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("apps") ?: JSONArray()
        val list = ArrayList<StoreAppListing>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val abisArr = o.optJSONArray("abis")
            val abis = if (abisArr != null && abisArr.length() > 0) {
                (0 until abisArr.length()).map { abisArr.getString(it) }
            } else {
                listOf("universal")
            }
            val cat = runCatching { StoreCategory.valueOf(o.optString("category", "UTILITIES")) }
                .getOrDefault(StoreCategory.UTILITIES)
            list.add(
                StoreAppListing(
                    id = o.optString("id", o.optString("packageName", "app_$i")),
                    name = o.optString("name", "Unknown App"),
                    packageName = o.optString("packageName", ""),
                    versionName = o.optString("versionName", "1.0"),
                    versionCode = o.optLong("versionCode", 1L),
                    sizeMb = o.optDouble("sizeMb", 0.0).toFloat(),
                    minSdk = o.optInt("minSdk", 24),
                    supportedAbis = abis,
                    category = cat,
                    tvCompatible = o.optBoolean("tvCompatible", true),
                    remoteFriendly = o.optBoolean("remoteFriendly", true),
                    lightweight = o.optBoolean("lightweight", false),
                    openSource = o.optBoolean("openSource", true),
                    summary = o.optString("summary", ""),
                    sourceLabel = o.optString("sourceLabel", repoLabel),
                    downloadUrl = o.optString("downloadUrl", "").ifBlank { null },
                    expectedSha256 = o.optString("sha256", "").ifBlank { null }
                )
            )
        }
        return list
    }
}
