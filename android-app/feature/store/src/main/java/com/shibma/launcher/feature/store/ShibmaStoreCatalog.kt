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

data class ResolvedGithubApk(
    val tag: String,
    val assetName: String,
    val downloadUrl: String,
    val sizeMb: Float
)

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
    val expectedSha256: String? = null,
    val githubRepo: String? = null,
    val assetHint: String? = null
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

    const val DEFAULT_REMOTE_CATALOG_URL =
        "https://raw.githubusercontent.com/Shibmagit/shibma-launcher/main/store/catalog.json"

    val DEFAULT_LISTINGS = listOf(
        StoreAppListing(
            id = "shibma-launcher",
            name = "Shibma Launcher",
            packageName = "com.shibma.launcher",
            versionName = "2.0.0",
            versionCode = 12L,
            sizeMb = 1.3f,
            minSdk = 24,
            supportedAbis = listOf("universal"),
            category = StoreCategory.UTILITIES,
            tvCompatible = true,
            remoteFriendly = true,
            lightweight = true,
            openSource = true,
            summary = "Lightweight Liquid Glass launcher built for Android 7.1.2+ / 1 GB RAM TV boxes.",
            sourceLabel = "GitHub (Shibmagit/shibma-launcher)",
            downloadUrl = "https://github.com/Shibmagit/shibma-launcher/releases/latest/download/Shibma-Launcher.apk",
            githubRepo = "Shibmagit/shibma-launcher"
        ),
        StoreAppListing(
            id = "caro-tv-remote",
            name = "CARO TV Remote",
            packageName = "com.uistb.remote",
            versionName = "1.4.0",
            versionCode = 5L,
            sizeMb = 11.3f,
            minSdk = 24,
            supportedAbis = listOf("universal"),
            category = StoreCategory.REMOTE_TOOLS,
            tvCompatible = false,
            remoteFriendly = true,
            lightweight = true,
            openSource = true,
            summary = "Phone companion remote (Wi-Fi ADB, Bluetooth HID, IR, full-screen Touchpad, Air Mouse & Voice).",
            sourceLabel = "GitHub (Shibmagit/caro-tv-remote)",
            downloadUrl = "https://github.com/Shibmagit/caro-tv-remote/releases/latest/download/CARO-TV-Remote.apk",
            githubRepo = "Shibmagit/caro-tv-remote"
        ),
        StoreAppListing(
            id = "smarttube-stable",
            name = "SmartTube",
            packageName = "com.teamsmart.videomanager.tv",
            versionName = "Latest",
            versionCode = 1L,
            sizeMb = 18.0f,
            minSdk = 17,
            supportedAbis = listOf("armeabi-v7a", "arm64-v8a", "universal"),
            category = StoreCategory.STREAMING,
            tvCompatible = true,
            remoteFriendly = true,
            lightweight = true,
            openSource = true,
            summary = "Ad-free, D-pad friendly open-source video client tuned cleanly for 1 GB RAM Android TV boxes.",
            sourceLabel = "GitHub (yuliskov/SmartTube)",
            downloadUrl = "https://github.com/yuliskov/SmartTube/releases/latest",
            githubRepo = "yuliskov/SmartTube"
        ),
        StoreAppListing(
            id = "nova-video-player",
            name = "Nova Video Player",
            packageName = "org.courville.nova",
            versionName = "Latest",
            versionCode = 1L,
            sizeMb = 24.0f,
            minSdk = 21,
            supportedAbis = listOf("armeabi-v7a", "arm64-v8a", "universal"),
            category = StoreCategory.MEDIA_PLAYERS,
            tvCompatible = true,
            remoteFriendly = true,
            lightweight = true,
            openSource = true,
            summary = "Open-source USB/SMB/local video player with Android TV Leanback UI and hardware decoding.",
            sourceLabel = "GitHub (nova-video-player/aos-AVP)",
            downloadUrl = "https://github.com/nova-video-player/aos-AVP/releases/latest",
            githubRepo = "nova-video-player/aos-AVP"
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
        )
    )

    fun fetchText(urlStr: String, acceptHeader: String = "application/json"): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6000
            readTimeout = 8000
            setRequestProperty("Accept", acceptHeader)
            setRequestProperty("User-Agent", "ShibmaLauncher-Store")
        }
        return try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    fun fetchJsonRepo(repoUrl: String): List<StoreAppListing> =
        parseJsonCatalog(fetchText(repoUrl), repoUrl)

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
                    expectedSha256 = o.optString("sha256", "").ifBlank { null },
                    githubRepo = o.optString("githubRepo", "").ifBlank { null },
                    assetHint = o.optString("assetHint", "").ifBlank { null }
                )
            )
        }
        return list
    }

    /**
     * Merges ordered listing layers so later entries (e.g., live remote catalog & custom repos)
     * override earlier built-in entries sharing the same `packageName` (or `id`).
     */
    fun mergeListings(vararg layers: List<StoreAppListing>): List<StoreAppListing> {
        val byKey = LinkedHashMap<String, StoreAppListing>()
        for (layer in layers) {
            for (item in layer) {
                val key = item.packageName.ifBlank { item.id }.lowercase()
                byKey[key] = item
            }
        }
        return byKey.values.toList()
    }

    fun resolveLatestGithubApk(
        githubRepo: String,
        deviceAbis: Array<String> = Build.SUPPORTED_ABIS,
        assetHint: String? = null
    ): ResolvedGithubApk? {
        val clean = githubRepo.trim().trim('/')
        if (!clean.contains('/')) return null
        val json = fetchText(
            "https://api.github.com/repos/$clean/releases/latest",
            acceptHeader = "application/vnd.github+json"
        )
        return parseLatestGithubApkJson(json, deviceAbis, assetHint)
    }

    fun parseLatestGithubApkJson(
        releaseJson: String,
        deviceAbis: Array<String>,
        assetHint: String? = null
    ): ResolvedGithubApk? {
        val obj = JSONObject(releaseJson)
        val tag = obj.optString("tag_name", "").ifBlank { "latest" }
        val assets = obj.optJSONArray("assets") ?: return null
        val hintLower = assetHint?.trim()?.lowercase()?.ifBlank { null }

        var bestScore = Int.MIN_VALUE
        var best: ResolvedGithubApk? = null

        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name", "")
            val url = a.optString("browser_download_url", "")
            if (!name.endsWith(".apk", ignoreCase = true) || url.isBlank()) continue

            val lower = name.lowercase()
            var score = 0
            if (lower.contains("debug") || lower.contains("unsigned")) score -= 200
            if (hintLower != null && lower.contains(hintLower)) score += 60

            val matchedAbi = deviceAbis.any { abiMatchesFilename(it, lower) }
            val hasAnyAbiToken = containsAnyAbiToken(lower)

            when {
                matchedAbi -> score += 45
                lower.contains("universal") -> score += 30
                !hasAnyAbiToken -> score += 18
                else -> score -= 80
            }

            if (lower.contains("fdroid") || lower.contains("release")) score += 8
            if (lower.contains("google-play") || lower.contains("legacy") || lower.contains("geckoincluded") || lower.contains("apksigner31")) {
                score -= 22
            }

            if (score > bestScore) {
                bestScore = score
                val bytes = a.optLong("size", 0L)
                best = ResolvedGithubApk(
                    tag = tag,
                    assetName = name,
                    downloadUrl = url,
                    sizeMb = if (bytes > 0L) bytes / (1024f * 1024f) else 0f
                )
            }
        }
        return best
    }

    private fun abiMatchesFilename(deviceAbi: String, lowerName: String): Boolean {
        return when (deviceAbi.lowercase()) {
            "armeabi-v7a" -> lowerName.contains("armeabi-v7a") || lowerName.contains("arm32v7") || lowerName.contains("arm32") || lowerName.contains("armv7")
            "arm64-v8a" -> lowerName.contains("arm64-v8a") || lowerName.contains("arm64v8") || lowerName.contains("arm64")
            "x86_64" -> lowerName.contains("x86_64") || lowerName.contains("x64")
            "x86" -> lowerName.contains("x86") && !lowerName.contains("x86_64")
            else -> lowerName.contains(deviceAbi.lowercase())
        }
    }

    private fun containsAnyAbiToken(lowerName: String): Boolean =
        lowerName.contains("armeabi-v7a") ||
            lowerName.contains("arm32v7") ||
            lowerName.contains("arm32") ||
            lowerName.contains("armv7") ||
            lowerName.contains("arm64-v8a") ||
            lowerName.contains("arm64v8") ||
            lowerName.contains("arm64") ||
            lowerName.contains("x86_64") ||
            lowerName.contains("x64") ||
            lowerName.contains("x86")
}
