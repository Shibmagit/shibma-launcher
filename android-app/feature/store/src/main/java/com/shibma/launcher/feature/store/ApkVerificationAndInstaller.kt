package com.shibma.launcher.feature.store

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.ProgressBar
import android.widget.Toast
import androidx.core.content.FileProvider
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.ReleaseInfo
import com.shibma.launcher.core.system.SelfUpdateChecker
import com.shibma.launcher.core.system.ShibmaPrefs
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

data class ApkVerificationReport(
    val file: File,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val sha256Hex: String,
    val sha256Matched: Boolean?,
    val signatureCertSha256: String,
    val signatureCertSha256Full: String,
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
        val certShaFull = if (certBytes != null) {
            MessageDigest.getInstance("SHA-256").digest(certBytes).joinToString("") { "%02X".format(it) }
        } else {
            ""
        }
        val certShaShort = if (certShaFull.isNotBlank()) certShaFull.take(24) + "…" else "Unavailable"

        val perms = pkgInfo.requestedPermissions?.toList() ?: emptyList()
        val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode else pkgInfo.versionCode.toLong()
        return ApkVerificationReport(
            file = apkFile,
            packageName = pkgInfo.packageName,
            versionName = pkgInfo.versionName ?: "?",
            versionCode = vCode,
            sha256Hex = sha256,
            sha256Matched = matched,
            signatureCertSha256 = certShaShort,
            signatureCertSha256Full = certShaFull,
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

/**
 * Shared TV-friendly in-launcher self-update check, signing-certificate verification,
 * and one-click download + install dialog flow.
 */
object LauncherUpdateFlow {

    private val downloadExecutor = Executors.newSingleThreadExecutor()

    fun checkAndPrompt(activity: Activity, manual: Boolean) {
        val prefs = ShibmaPrefs(activity)
        if (!manual && !prefs.isAutoUpdateCheckEnabled()) return
        if (manual) {
            Toast.makeText(activity, "Checking GitHub Releases for Shibma updates…", Toast.LENGTH_SHORT).show()
        }

        SelfUpdateChecker.checkLatestReleaseAsync(activity) { info ->
            activity.runOnUiThread {
                if (activity.isFinishing) return@runOnUiThread
                if (info == null) {
                    if (manual) {
                        Toast.makeText(activity, "No published GitHub Release found yet or offline.", Toast.LENGTH_LONG).show()
                    }
                    return@runOnUiThread
                }
                if (!info.isNewer) {
                    if (manual) {
                        Toast.makeText(
                            activity,
                            "Shibma Launcher is up to date (v${info.currentVersion}, latest ${info.latestTag}).",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    return@runOnUiThread
                }
                if (!manual && info.latestTag == prefs.getLastDismissedUpdateTag()) {
                    return@runOnUiThread
                }
                showUpdateAvailableDialog(activity, prefs, info)
            }
        }
    }

    private fun showUpdateAvailableDialog(activity: Activity, prefs: ShibmaPrefs, info: ReleaseInfo) {
        val notes = info.notes.ifBlank { "New improvements & fixes available on GitHub Releases." }
        val message = "Installed: v${info.currentVersion}\nAvailable: ${info.latestTag}\n\n$notes"

        AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Shibma Update Available (${info.latestTag})")
            .setMessage(message)
            .setPositiveButton("Download & Update") { _, _ ->
                val url = info.apkDownloadUrl
                if (!url.isNullOrBlank()) {
                    downloadAndInstallSelfUpdate(activity, info.latestTag, url)
                } else {
                    runCatching {
                        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl)))
                    }
                }
            }
            .setNeutralButton("Skip ${info.latestTag}") { _, _ ->
                prefs.setLastDismissedUpdateTag(info.latestTag)
            }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun downloadAndInstallSelfUpdate(activity: Activity, tag: String, apkUrl: String) {
        val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            setPadding(40, 24, 40, 8)
        }
        val dlg = AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Downloading Shibma $tag…")
            .setView(bar)
            .setCancelable(false)
            .show()

        downloadExecutor.execute {
            val outcome = runCatching {
                val file = ApkVerificationAndInstaller.downloadApk(activity, apkUrl, "Shibma-Launcher-$tag.apk") { pct ->
                    activity.runOnUiThread { bar.progress = pct }
                }
                ApkVerificationAndInstaller.inspectApk(activity, file)
            }
            activity.runOnUiThread {
                dlg.dismiss()
                if (activity.isFinishing) return@runOnUiThread
                outcome.onSuccess { report ->
                    if (report == null) {
                        Toast.makeText(activity, "Invalid update APK downloaded", Toast.LENGTH_LONG).show()
                        return@onSuccess
                    }
                    val installedCert = SelfUpdateChecker.installedSigningCertSha256(activity)
                    val certMatches = installedCert.isNullOrBlank() ||
                        report.signatureCertSha256Full.isBlank() ||
                        installedCert.equals(report.signatureCertSha256Full, ignoreCase = true)

                    if (!certMatches) {
                        AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                            .setTitle("Signing Certificate Mismatch")
                            .setMessage(
                                "The downloaded APK has a different signing certificate than your currently installed Shibma Launcher.\n\n" +
                                    "Installed Cert: ${installedCert?.take(20)}…\n" +
                                    "Update Cert: ${report.signatureCertSha256}\n\n" +
                                    "Android will block an in-place upgrade unless both APKs use the same release keystore. Back up settings first if you uninstall the old build."
                            )
                            .setPositiveButton("Try Install Anyway") { _, _ -> launchInstallerSafely(activity, report.file) }
                            .setNegativeButton("Cancel", null)
                            .show()
                    } else {
                        launchInstallerSafely(activity, report.file)
                    }
                }.onFailure { err ->
                    Toast.makeText(activity, "Update download failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun launchInstallerSafely(activity: Activity, apkFile: File) {
        if (!ApkVerificationAndInstaller.canRequestPackageInstalls(activity)) {
            Toast.makeText(activity, "Enable Install Unknown Apps for Shibma Launcher first", Toast.LENGTH_LONG).show()
            ApkVerificationAndInstaller.launchUnknownSourcesSettings(activity)
        } else {
            ApkVerificationAndInstaller.promptSystemInstall(activity, apkFile)
        }
    }
}
