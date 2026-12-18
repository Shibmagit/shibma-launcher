package com.shibma.launcher.core.system

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

data class ReleaseInfo(
    val latestTag: String,
    val currentVersion: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?,
    val notes: String,
    val isNewer: Boolean
)

/**
 * Checks GitHub Releases API for direct in-launcher Shibma Launcher & companion updates
 * and exposes the running app's signing-certificate SHA-256 fingerprint to catch key mismatches.
 */
object SelfUpdateChecker {

    private val executor = Executors.newSingleThreadExecutor()

    fun getInstalledVersionName(context: Context): String {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
    }

    @Suppress("DEPRECATION")
    fun installedSigningCertSha256(context: Context): String? {
        return runCatching {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val info = pm.getPackageInfo(context.packageName, flags)
            val bytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return null
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02X".format(it) }
        }.getOrNull()
    }

    fun checkLatestReleaseAsync(
        context: Context,
        repoSlug: String = "Shibmagit/shibma-launcher",
        onResult: (ReleaseInfo?) -> Unit
    ) {
        val current = getInstalledVersionName(context)
        executor.execute {
            val info = fetchLatestReleaseSync(currentVersion = current, repoSlug = repoSlug)
            onResult(info)
        }
    }

    fun fetchLatestReleaseSync(
        currentVersion: String,
        repoSlug: String = "Shibmagit/shibma-launcher"
    ): ReleaseInfo? {
        return runCatching {
            val conn = (URL("https://api.github.com/repos/$repoSlug/releases/latest").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 6000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ShibmaLauncher-Updater")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@runCatching null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            parseReleaseJson(body, currentVersion)
        }.getOrNull()
    }

    fun parseReleaseJson(jsonBody: String, currentVersion: String): ReleaseInfo? {
        val json = JSONObject(jsonBody)
        val tag = json.optString("tag_name", "").ifBlank { return null }
        val htmlUrl = json.optString("html_url", "")
        val notes = json.optString("body", "").take(600)
        val assets = json.optJSONArray("assets") ?: JSONArray()
        var apkUrl: String? = null
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name", "")
            val url = a.optString("browser_download_url", "")
            if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                apkUrl = url
                break
            }
        }
        return ReleaseInfo(
            latestTag = tag,
            currentVersion = currentVersion,
            releaseUrl = htmlUrl,
            apkDownloadUrl = apkUrl,
            notes = notes,
            isNewer = isNewerVersion(tag, currentVersion)
        )
    }

    fun isNewerVersion(remoteTag: String, localVersion: String): Boolean {
        val r = parseNumericParts(remoteTag)
        val l = parseNumericParts(localVersion)
        val len = maxOf(r.size, l.size)
        for (i in 0 until len) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    private fun parseNumericParts(ver: String): List<Int> {
        val cleaned = ver.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        return cleaned.split('.').mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
    }
}
