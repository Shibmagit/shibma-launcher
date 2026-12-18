package com.shibma.launcher.feature.store

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.SelfUpdateChecker
import com.shibma.launcher.core.system.ShibmaPrefs
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Shibma Store:
 * - Modular TV-filtered catalogue + search + categories + trusted JSON repos
 * - Installed version & update checks + ABI/SDK compatibility filters
 * - Real download manager + SHA-256/signature/permissions verification dialog
 * - Local & USB flash drive APK scanner + explicit user-approved installer
 */
class ShibmaStoreActivity : AppCompatActivity() {

    private lateinit var prefs: ShibmaPrefs
    private lateinit var tokens: ThemeTokens
    private var lowRam = false

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val allListings = ArrayList<StoreAppListing>(ShibmaStoreCatalogue.DEFAULT_LISTINGS)
    private var selectedCategory = StoreCategory.ALL
    private var searchQuery = ""

    private lateinit var listContainer: LinearLayout
    private lateinit var statusView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ShibmaPrefs(this)
        val snap = LowRamMonitor.readSnapshot(this)
        lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        tokens = ThemeEngine.resolve(prefs.getThemeConfig(), lowRamMode = lowRam)

        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val rootFrame = FrameLayout(this)
        val backdrop = LiquidGlassBackdropView(this).apply { applyTheme(tokens, lowRamMode = lowRam) }
        rootFrame.addView(backdrop)

        val scroll = ScrollView(this)
        val mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(26), dp(20), dp(26), dp(26))
        }

        mainCol.addView(TextView(this).apply {
            text = "Shibma Store"
            textSize = 23f
            typeface = tokens.fontTypeface
            setTextColor(tokens.primaryTextColor)
        })
        statusView = TextView(this).apply {
            text = "Curated Open-Source TV Apps • ABI: ${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"} • API ${Build.VERSION.SDK_INT}"
            textSize = 12.5f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(2), 0, dp(12))
        }
        mainCol.addView(statusView)

        // Action Bar: Search + Add Repo + Scan USB/Local APKs + Clear Downloaded Cache
        val toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        val searchBox = EditText(this).apply {
            hint = "Search Shibma Store..."
            setHintTextColor(tokens.secondaryTextColor)
            setTextColor(tokens.primaryTextColor)
            textSize = 13.5f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f).apply {
                marginEnd = dp(8)
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    searchQuery = s?.toString()?.trim().orEmpty()
                    renderCatalogue()
                }
            })
        }
        toolsRow.addView(searchBox)
        toolsRow.addView(makeActionChip("USB / Local APKs") { showLocalUsbApksDialog() })
        toolsRow.addView(makeActionChip("+ Trusted Repo") { showAddRepoDialog() })
        toolsRow.addView(makeActionChip("Refresh") { refreshCustomRepos() })
        mainCol.addView(toolsRow)

        // Quick Category Filter Row
        val catScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        val catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            StoreCategory.ALL,
            StoreCategory.UPDATES,
            StoreCategory.FAVOURITES,
            StoreCategory.MEDIA_PLAYERS,
            StoreCategory.STREAMING,
            StoreCategory.UTILITIES,
            StoreCategory.REMOTE_TOOLS,
            StoreCategory.FILE_MANAGERS
        ).forEach { cat ->
            catRow.addView(makeActionChip(cat.title) {
                selectedCategory = cat
                renderCatalogue()
            })
        }
        catScroll.addView(catRow)
        mainCol.addView(catScroll)

        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        mainCol.addView(listContainer)

        scroll.addView(mainCol)
        rootFrame.addView(scroll)
        setContentView(rootFrame)

        renderCatalogue()
        refreshCustomRepos()
    }

    override fun onDestroy() {
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun refreshCustomRepos() {
        val urls = prefs.getStoreRepoUrls()
        statusView.text = "Syncing Shibma releases & ${urls.size} trusted repo(s)…"
        ioExecutor.execute {
            val loaded = ArrayList<StoreAppListing>(ShibmaStoreCatalogue.DEFAULT_LISTINGS)
            // Enrich Shibma Launcher & CARO TV Remote with live GitHub Release versions
            val selfRel = SelfUpdateChecker.fetchLatestReleaseSync("0.0.0", "Shibmagit/shibma-launcher")
            if (selfRel != null) {
                val idx = loaded.indexOfFirst { it.id == "shibma-launcher" }
                if (idx >= 0) {
                    val cur = loaded[idx]
                    loaded[idx] = cur.copy(
                        versionName = selfRel.latestTag,
                        versionCode = if (selfRel.isNewer) maxOf(cur.versionCode, 999L) else cur.versionCode,
                        downloadUrl = selfRel.apkDownloadUrl ?: cur.downloadUrl
                    )
                }
            }
            val remoteRel = SelfUpdateChecker.fetchLatestReleaseSync("0.0.0", "Shibmagit/caro-tv-remote")
            if (remoteRel != null) {
                val idx = loaded.indexOfFirst { it.id == "caro-tv-remote" }
                if (idx >= 0) {
                    val cur = loaded[idx]
                    loaded[idx] = cur.copy(
                        versionName = remoteRel.latestTag,
                        downloadUrl = remoteRel.apkDownloadUrl ?: cur.downloadUrl
                    )
                }
            }
            urls.forEach { url ->
                runCatching { ShibmaStoreCatalogue.fetchJsonRepo(url) }.getOrNull()?.let { entries ->
                    loaded.addAll(entries)
                }
            }
            runOnUiThread {
                allListings.clear()
                allListings.addAll(loaded.distinctBy { it.id })
                statusView.text = "Loaded ${allListings.size} catalogue entries • Live GitHub sync complete"
                renderCatalogue()
            }
        }
    }

    private fun renderCatalogue() {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        listContainer.removeAllViews()

        val favs = prefs.getStoreFavoriteIds()
        val filtered = allListings.filter { app ->
            val installedVer = installedVersionCode(app.packageName)
            val catOk = when (selectedCategory) {
                StoreCategory.ALL -> true
                StoreCategory.FAVOURITES -> app.id in favs
                StoreCategory.UPDATES -> installedVer != null && app.versionCode > installedVer
                else -> app.category == selectedCategory
            }
            val qOk = searchQuery.isBlank() ||
                app.name.contains(searchQuery, true) ||
                app.packageName.contains(searchQuery, true) ||
                app.summary.contains(searchQuery, true)
            catOk && qOk
        }

        if (filtered.isEmpty()) {
            val querySuffix = if (searchQuery.isNotBlank()) " / \"$searchQuery\"" else ""
            listContainer.addView(TextView(this).apply {
                text = "No apps match \"${selectedCategory.title}\"$querySuffix"
                textSize = 14f
                setTextColor(tokens.secondaryTextColor)
                setPadding(dp(8), dp(24), dp(8), dp(24))
            })
            return
        }

        filtered.forEach { listing ->
            val compatible = listing.isCompatibleWithDevice()
            val installedVer = installedVersionCode(listing.packageName)
            val isFav = listing.id in favs

            val card = LiquidGlassCardView(this).apply {
                isFocusable = true
                isClickable = true
                setCornerRadiusDp(16f)
                applyTheme(tokens, lowRam)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
                setPadding(dp(16), dp(14), dp(16), dp(14))
                setOnClickListener { showListingDetailDialog(listing) }
            }

            val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val badges = buildList {
                if (listing.tvCompatible) add("TV Ready")
                if (listing.remoteFriendly) add("Remote OK")
                if (listing.lightweight) add("Lightweight")
                if (isFav) add("★ Fav")
                if (installedVer != null) {
                    add(if (listing.versionCode > installedVer) "Update Ready" else "Installed")
                }
            }.joinToString(" · ")

            row.addView(TextView(this).apply {
                text = "${listing.name}  •  ${listing.versionName}  •  ${String.format(Locale.US, "%.1f MB", listing.sizeMb)}"
                textSize = 15.5f
                typeface = tokens.fontTypeface
                setTextColor(tokens.primaryTextColor)
            })
            row.addView(TextView(this).apply {
                text = "${listing.category.title} · $badges · " +
                    if (compatible) "Compatible (API ${listing.minSdk}+)" else "Requires API ${listing.minSdk}+"
                textSize = 12f
                setTextColor(if (compatible) tokens.accentColor else 0xFFF59E0B.toInt())
                setPadding(0, dp(4), 0, dp(4))
            })
            row.addView(TextView(this).apply {
                text = "${listing.summary}\nSource: ${listing.sourceLabel}"
                textSize = 12f
                setTextColor(tokens.secondaryTextColor)
            })
            card.addView(row)
            listContainer.addView(card)
        }
    }

    private fun showListingDetailDialog(listing: StoreAppListing) {
        val isFav = listing.id in prefs.getStoreFavoriteIds()
        val msg = StringBuilder().apply {
            appendLine("Package: ${listing.packageName}")
            appendLine("Version: ${listing.versionName} (Code ${listing.versionCode})")
            appendLine("Minimum Android SDK: API ${listing.minSdk}")
            appendLine("Architectures: ${listing.supportedAbis.joinToString(", ")}")
            appendLine("Source: ${listing.sourceLabel}")
            appendLine()
            appendLine(listing.summary)
            if (!listing.expectedSha256.isNullOrBlank()) {
                appendLine("\nExpected SHA-256: ${listing.expectedSha256.take(20)}…")
            }
            append("\nSecurity Note: Every APK is inspected for package ID, certificate signature & permissions and always requires your explicit install approval.")
        }.toString()

        val builder = AlertDialog.Builder(this)
            .setTitle(listing.name)
            .setMessage(msg)
            .setNeutralButton(if (isFav) "Unfavourite" else "Favourite") { _, _ ->
                prefs.toggleStoreFavorite(listing.id)
                renderCatalogue()
            }
            .setNegativeButton("Close", null)

        val url = listing.downloadUrl
        if (!url.isNullOrBlank()) {
            val actionText = if (url.endsWith(".apk", ignoreCase = true)) {
                "Download & Verify APK"
            } else {
                "Open Release Page"
            }
            builder.setPositiveButton(actionText) { _, _ ->
                if (url.endsWith(".apk", ignoreCase = true)) {
                    startDownloadAndVerify(listing.name, url, listing.expectedSha256)
                } else {
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
        }
        builder.show()
    }

    private fun startDownloadAndVerify(title: String, url: String, expectedSha256: String?) {
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            setPadding(40, 24, 40, 8)
        }
        val dlg = AlertDialog.Builder(this)
            .setTitle("Downloading $title…")
            .setView(progress)
            .setCancelable(false)
            .show()

        ioExecutor.execute {
            val result = runCatching {
                val apkFile = ApkVerificationAndInstaller.downloadApk(this, url, title) { pct ->
                    runOnUiThread { progress.progress = pct }
                }
                val report = ApkVerificationAndInstaller.inspectApk(this, apkFile, expectedSha256)
                apkFile to report
            }
            runOnUiThread {
                dlg.dismiss()
                result.onSuccess { (file, report) ->
                    if (report == null) {
                        Toast.makeText(this, "Downloaded file could not be parsed as a valid APK", Toast.LENGTH_LONG).show()
                    } else {
                        showVerificationInstallPrompt(report)
                    }
                }.onFailure { err ->
                    AlertDialog.Builder(this)
                        .setTitle("Download Stopped")
                        .setMessage(err.message ?: "Unable to fetch APK")
                        .setPositiveButton("Open in Browser") { _, _ ->
                            runCatching {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }
                        .setNegativeButton("Close", null)
                        .show()
                }
            }
        }
    }

    private fun showVerificationInstallPrompt(report: ApkVerificationReport) {
        val shaLine = when (report.sha256Matched) {
            true -> "SHA-256 Verified: MATCH"
            false -> "WARNING: SHA-256 MISMATCH!"
            null -> "File SHA-256: ${report.sha256Hex.take(24)}…"
        }
        val permsText = if (report.permissions.isEmpty()) {
            "None"
        } else {
            report.permissions.take(6).joinToString("\n • ") { it.substringAfterLast('.') } +
                if (report.permissions.size > 6) "\n • (+${report.permissions.size - 6} more)" else ""
        }
        val details = """
            Package: ${report.packageName}
            Version: ${report.versionName} (${report.versionCode}) • ${String.format(Locale.US, "%.1f MB", report.sizeMb)}
            Cert Fingerprint: ${report.signatureCertSha256}
            $shaLine

            Requested Permissions:
             • $permsText

            Proceed to Android's official install confirmation?
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("Verify APK Before Install")
            .setMessage(details)
            .setPositiveButton("Install Now") { _, _ ->
                if (!ApkVerificationAndInstaller.canRequestPackageInstalls(this)) {
                    Toast.makeText(this, "Allow Unknown Apps for Shibma Launcher first", Toast.LENGTH_LONG).show()
                    ApkVerificationAndInstaller.launchUnknownSourcesSettings(this)
                } else {
                    ApkVerificationAndInstaller.promptSystemInstall(this, report.file)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showLocalUsbApksDialog() {
        val apks = ApkVerificationAndInstaller.scanLocalAndUsbApks(this)
        if (apks.isEmpty()) {
            Toast.makeText(this, "No .apk files found in Downloads or mounted USB storage", Toast.LENGTH_LONG).show()
            return
        }
        val names = apks.map { "${it.name} (${String.format(Locale.US, "%.1f MB", it.length() / (1024f * 1024f))})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Local & USB APKs (${apks.size})")
            .setItems(names) { _, idx ->
                val report = ApkVerificationAndInstaller.inspectApk(this, apks[idx])
                if (report != null) {
                    showVerificationInstallPrompt(report)
                } else {
                    Toast.makeText(this, "Could not inspect ${apks[idx].name}", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showAddRepoDialog() {
        val input = EditText(this).apply {
            hint = "https://example.com/shibma-repo.json"
        }
        AlertDialog.Builder(this)
            .setTitle("Trusted JSON Repositories")
            .setMessage("Add a JSON repository URL (active repos: ${prefs.getStoreRepoUrls().size})")
            .setView(input)
            .setPositiveButton("Add & Sync") { _, _ ->
                val u = input.text.toString().trim()
                if (u.startsWith("http")) {
                    prefs.addStoreRepoUrl(u)
                    refreshCustomRepos()
                }
            }
            .setNeutralButton("Clear Custom Repos") { _, _ ->
                prefs.getStoreRepoUrls().forEach { prefs.removeStoreRepoUrl(it) }
                refreshCustomRepos()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun makeActionChip(label: String, onClick: () -> Unit): LiquidGlassCardView {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        return LiquidGlassCardView(this).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(12f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { onClick() }
            addView(TextView(context).apply {
                text = label
                textSize = 12f
                setTextColor(tokens.accentColor)
            })
        }
    }

    @Suppress("DEPRECATION")
    private fun installedVersionCode(pkg: String): Long? {
        return runCatching {
            val info = packageManager.getPackageInfo(pkg, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        }.getOrNull()
    }
}
