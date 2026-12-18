package com.shibma.launcher.feature.store

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.shibma.launcher.core.system.DeviceInfoProvider
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ApkVerificationReport(
    val file: File,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val sha256Hex: String,
    val sha256Matched: Boolean?,
    val signatureCertSha256: String,
    val permissions: List<String>,
    val sizeMb: Float
)

object ApkVerificationAndInstaller {

    fun downloadApk(
        context: Context,
        urlString: String,
        targetName: String,
        onProgress: (Int) -> Unit
    ): File {
        val dir = File(context.externalCacheDir ?: context.cacheDir, "shibma_apks").apply { mkdirs() }
        val safeName = targetName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val outFile = File(dir, if (safeName.endsWith(".apk")) safeName else "$safeName.apk")

        var currentUrl = urlString
        var redirects = 0
        var conn: HttpURLConnection
        while (true) {
            conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "ShibmaLauncher-Store")
            }
            val code = conn.responseCode
            if (code in 300..399 && redirects < 5) {
                val loc = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                currentUrl = URL(URL(currentUrl), loc).toString()
                redirects++
            } else {
                break
            }
        }

        if (conn.responseCode !in 200..299) {
            val code = conn.responseCode
            conn.disconnect()
            throw IllegalStateException("HTTP $code from $urlString")
        }

        val contentType = conn.contentType.orEmpty()
        if (contentType.contains("text/html", ignoreCase = true)) {
            conn.disconnect()
            throw IllegalStateException("Link points to an HTML release page rather than a direct .apk file")
        }

        val total = conn.contentLengthLong.coerceAtLeast(1L)
        conn.inputStream.use { input ->
            FileOutputStream(outFile).use { output ->
                val buf = ByteArray(16 * 1024)
                var downloaded = 0L
                var read: Int
                while (input.read(buf).also { read = it } != -1) {
                    output.write(buf, 0, read)
                    downloaded += read
                    onProgress(((downloaded * 100L) / total).toInt().coerceIn(0, 100))
                }
            }
        }
        conn.disconnect()
        return outFile
    }

    @Suppress("DEPRECATION")
    fun inspectApk(context: Context, apkFile: File, expectedSha256: String? = null): ApkVerificationReport? {
        if (!apkFile.exists() || !apkFile.canRead()) return null
        val pm = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
        val pkgInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return null
        val sha256 = computeFileSha256(apkFile)
        val matched = expectedSha256?.takeIf { it.isNotBlank() }?.equals(sha256, ignoreCase = true)

        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        }
        val certSha = if (certBytes != null) {
            MessageDigest.getInstance("SHA-256").digest(certBytes).joinToString("") { "%02X".format(it) }.take(24) + "…"
        } else {
            "Unavailable"
        }

        val perms = pkgInfo.requestedPermissions?.toList() ?: emptyList()
        val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode else pkgInfo.versionCode.toLong()
        return ApkVerificationReport(
            file = apkFile,
            packageName = pkgInfo.packageName,
            versionName = pkgInfo.versionName ?: "?",
            versionCode = vCode,
            sha256Hex = sha256,
            sha256Matched = matched,
            signatureCertSha256 = certSha,
            permissions = perms,
            sizeMb = apkFile.length() / (1024f * 1024f)
        )
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun launchUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        }
    }

    /**
     * Explicit user-approved APK install dialog using FileProvider (API 24+ safe; never silent).
     */
    fun promptSystemInstall(context: Context, apkFile: File): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun scanLocalAndUsbApks(context: Context): List<File> {
        val dirs = ArrayList<File>()
        runCatching {
            dirs.add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))
        }
        context.externalCacheDir?.let { dirs.add(File(it, "shibma_apks")) }
        DeviceInfoProvider.discoverExternalMounts().forEach { vol ->
            dirs.add(File(vol.path))
        }

        val found = LinkedHashMap<String, File>()
        dirs.forEach { root ->
            if (!root.exists() || !root.isDirectory || !root.canRead()) return@forEach
            root.listFiles()?.forEach { f ->
                if (f.isFile && f.extension.equals("apk", ignoreCase = true) && f.canRead()) {
                    found[f.absolutePath] = f
                }
            }
        }
        return found.values.sortedByDescending { it.lastModified() }
    }

    private fun computeFileSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { ins ->
            val buf = ByteArray(16 * 1024)
            var n: Int
            while (ins.read(buf).also { n = it } != -1) {
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
