package com.shibma.launcher.feature.store

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.shibma.launcher.core.design.DrawerActionItem
import com.shibma.launcher.core.design.GlassSideDrawerHost
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvGlassUi
import com.shibma.launcher.core.design.TvIconKind
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.SelfUpdateChecker
import com.shibma.launcher.core.system.ShibmaPrefs
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Shibma Store — TV-native Glass Marketplace UI:
 * - Crisp icon-pill category bar, Search overlay, Trusted JSON repos, USB/Local APK verification
 * - Live GitHub Release version sync + SHA-256 & cert inspection before explicit install approval
 */
class ShibmaStoreActivity : AppCompatActivity() {

    private lateinit var prefs: ShibmaPrefs
    private lateinit var tokens: ThemeTokens
    private var lowRam = false

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val allListings = ArrayList<StoreAppListing>(ShibmaStoreCatalogue.DEFAULT_LISTINGS)
    private var selectedCategory = StoreCategory.ALL
    private var searchQuery = ""

    private lateinit var mainCol: LinearLayout
    private lateinit var statusView: TextView
    private lateinit var catRow: LinearLayout
    private lateinit var listContainer: LinearLayout
    private lateinit var drawerHost: GlassSideDrawerHost

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ShibmaPrefs(this)
        val snap = LowRamMonitor.readSnapshot(this)
        lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        tokens = ThemeEngine.resolve(prefs.getThemeConfig(), lowRamMode = lowRam)

        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val rootFrame = FrameLayout(this)
        rootFrame.addView(LiquidGlassBackdropView(this).apply { applyTheme(tokens, lowRamMode = lowRam) })

        mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(26), dp(20), dp(26), dp(20))
        }

        val topHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(this).apply {
            text = "Shibma Store"
            textSize = 24f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
        })
        statusView = TextView(this).apply {
            text = "Open-source TV catalogue · ABI ${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"} · API ${Build.VERSION.SDK_INT}"
            textSize = 12f
            setTextColor(tokens.secondaryTextColor)
        }
        titleCol.addView(statusView)
        topHeader.addView(titleCol)

        topHeader.addView(TvGlassUi.makeIconPill(this, "Search", TvIconKind.SEARCH, tokens, lowRam) { showSearchOverlay() })
        topHeader.addView(TvGlassUi.makeIconPill(this, "USB APKs", TvIconKind.FILE_MANAGER, tokens, lowRam) { showLocalUsbApksDrawer() })
        topHeader.addView(TvGlassUi.makeIconPill(this, "+ Repo", TvIconKind.STORE, tokens, lowRam) { showAddRepoOverlay() })
        topHeader.addView(TvGlassUi.makeIconPill(this, "Sync", TvIconKind.UPDATE, tokens, lowRam, highlighted = true) { refreshCustomRepos() })
        mainCol.addView(topHeader)

        val catScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }
        catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        catScroll.addView(catRow)
        mainCol.addView(catScroll)

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listContainer)
        mainCol.addView(scroll)

        rootFrame.addView(mainCol)
        drawerHost = GlassSideDrawerHost(rootFrame, mainCol)
        TvGlassUi.attachFocusOverlay(rootFrame, tokens, prefs.isFocusGlideEnabled())
        setContentView(rootFrame)

        val initialCached = prefs.getCachedStoreCatalogJson()?.let { raw ->
            runCatching { ShibmaStoreCatalogue.parseJsonCatalog(raw, "Shibma Remote Catalog") }.getOrNull()
        }
        if (!initialCached.isNullOrEmpty()) {
            allListings.clear()
            allListings.addAll(ShibmaStoreCatalogue.mergeListings(ShibmaStoreCatalogue.DEFAULT_LISTINGS, initialCached))
        }

        rebuildCategories()
        renderCatalogue()
        refreshCustomRepos()
    }

    override fun onDestroy() {
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (drawerHost.isOpen()) {
                drawerHost.dismiss()
                return true
            }
            if (searchQuery.isNotBlank()) {
                searchQuery = ""
                rebuildCategories()
                renderCatalogue()
                return true
            }
            if (selectedCategory != StoreCategory.ALL) {
                selectedCategory = StoreCategory.ALL
                rebuildCategories()
                renderCatalogue()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun rebuildCategories() {
        catRow.removeAllViews()
        listOf(
            StoreCategory.ALL,
            StoreCategory.UPDATES,
            StoreCategory.FAVOURITES,
            StoreCategory.STREAMING,
            StoreCategory.MEDIA_PLAYERS,
            StoreCategory.ENTERTAINMENT,
            StoreCategory.BROWSERS,
            StoreCategory.GAMES,
            StoreCategory.UTILITIES,
            StoreCategory.FILE_MANAGERS,
            StoreCategory.REMOTE_TOOLS
        ).forEach { cat ->
            catRow.addView(
                TvGlassUi.makeIconPill(this, cat.title, if (cat == StoreCategory.FAVOURITES) TvIconKind.STAR else null, tokens, lowRam, highlighted = cat == selectedCategory) {
                    selectedCategory = cat
                    rebuildCategories()
                    renderCatalogue()
                }
            )
        }
    }

    private fun refreshCustomRepos() {
        val urls = prefs.getStoreRepoUrls()
        statusView.text = "Syncing live Shibma catalog & ${urls.size} custom repo(s)…"
        ioExecutor.execute {
            val cachedRemote = prefs.getCachedStoreCatalogJson()?.let { raw ->
                runCatching { ShibmaStoreCatalogue.parseJsonCatalog(raw, "Shibma Remote Catalog (Cached)") }.getOrNull()
            } ?: emptyList()

            var liveRemoteOk = false
            val liveRemote = runCatching {
                val raw = ShibmaStoreCatalogue.fetchText(ShibmaStoreCatalogue.DEFAULT_REMOTE_CATALOG_URL)
                val parsed = ShibmaStoreCatalogue.parseJsonCatalog(raw, "Shibma Remote Catalog")
                if (parsed.isNotEmpty()) {
                    prefs.setCachedStoreCatalogJson(raw)
                    liveRemoteOk = true
                }
                parsed
            }.getOrNull() ?: cachedRemote

            val customEntries = ArrayList<StoreAppListing>()
            urls.forEach { url ->
                runCatching { ShibmaStoreCatalogue.fetchJsonRepo(url) }.getOrNull()?.let { customEntries.addAll(it) }
            }

            val merged = ShibmaStoreCatalogue.mergeListings(
                ShibmaStoreCatalogue.DEFAULT_LISTINGS,
                liveRemote,
                customEntries
            ).toMutableList()

            val selfRel = SelfUpdateChecker.fetchLatestReleaseSync("0.0.0", "Shibmagit/shibma-launcher")
            if (selfRel != null) {
                val idx = merged.indexOfFirst { it.id == "shibma-launcher" }
                if (idx >= 0) {
                    val cur = merged[idx]
                    merged[idx] = cur.copy(
                        versionName = selfRel.latestTag,
                        versionCode = if (selfRel.isNewer) maxOf(cur.versionCode, 999L) else cur.versionCode,
                        downloadUrl = selfRel.apkDownloadUrl ?: cur.downloadUrl
                    )
                }
            }
            val remoteRel = SelfUpdateChecker.fetchLatestReleaseSync("0.0.0", "Shibmagit/caro-tv-remote")
            if (remoteRel != null) {
                val idx = merged.indexOfFirst { it.id == "caro-tv-remote" }
                if (idx >= 0) {
                    val cur = merged[idx]
                    merged[idx] = cur.copy(
                        versionName = remoteRel.latestTag,
                        downloadUrl = remoteRel.apkDownloadUrl ?: cur.downloadUrl
                    )
                }
            }

            val syncLabel = if (liveRemoteOk) "Live catalog synced" else if (cachedRemote.isNotEmpty()) "Cached catalog" else "Built-in catalog"
            runOnUiThread {
                allListings.clear()
                allListings.addAll(merged)
                statusView.text = "$syncLabel (${allListings.size} apps) · SHA-256 & signature verification active"
                renderCatalogue()
            }
        }
    }

    private fun renderCatalogue() {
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
                setPadding(12, 36, 12, 36)
            })
            return
        }

        filtered.forEach { listing ->
            val compatible = listing.isCompatibleWithDevice()
            val installedVer = installedVersionCode(listing.packageName)
            val isFav = listing.id in favs
            val badges = buildList {
                if (listing.tvCompatible) add("TV Ready")
                if (listing.remoteFriendly) add("Remote OK")
                if (listing.lightweight) add("1GB Safe")
                if (installedVer != null) add(if (listing.versionCode > installedVer) "Update Ready" else "Installed")
                if (!compatible) add("SDK ${listing.minSdk}+ Req")
            }.joinToString(" · ")

            listContainer.addView(
                TvGlassUi.makeActionRowCard(
                    context = this,
                    title = "${listing.name}  •  ${listing.versionName}  •  ${String.format(Locale.US, "%.1f MB", listing.sizeMb)}",
                    subtitle = "$badges · ${listing.sourceLabel}\n${listing.summary}",
                    iconKind = if (isFav) TvIconKind.STAR else TvIconKind.STORE,
                    selected = installedVer != null,
                    tokens = tokens,
                    lowRam = lowRam
                ) {
                    showListingDrawer(listing)
                }
            )
        }
    }

    private fun showListingDrawer(listing: StoreAppListing) {
        val isFav = listing.id in prefs.getStoreFavoriteIds()
        val url = listing.downloadUrl
        val actions = ArrayList<DrawerActionItem>()

        val ghRepo = listing.githubRepo
        if (!ghRepo.isNullOrBlank()) {
            actions.add(
                DrawerActionItem(
                    title = "Download Latest & Install (GitHub)",
                    subtitle = "Auto-selects best APK for ${Build.SUPPORTED_ABIS.firstOrNull() ?: "device"} · verifies SHA-256 & cert",
                    icon = TvIconKind.UPDATE,
                    selected = true
                ) {
                    resolveAndDownloadFromGithub(listing, ghRepo)
                }
            )
            if (!url.isNullOrBlank() && !url.endsWith(".apk", ignoreCase = true)) {
                actions.add(
                    DrawerActionItem(
                        title = "Open Official Release Page",
                        subtitle = url,
                        icon = TvIconKind.STORE
                    ) {
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                )
            }
        } else if (!url.isNullOrBlank()) {
            val isDirectApk = url.endsWith(".apk", ignoreCase = true)
            actions.add(
                DrawerActionItem(
                    title = if (isDirectApk) "Download, Verify & Install APK" else "Open Official Download Page",
                    subtitle = "SHA-256 + certificate signature inspected before Android install prompt",
                    icon = TvIconKind.UPDATE,
                    selected = true
                ) {
                    if (isDirectApk) {
                        startDownloadAndVerify(listing.name, url, listing.expectedSha256)
                    } else {
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
            )
        }
        actions.add(
            DrawerActionItem(if (isFav) "Remove from Favourites" else "Add to Favourites", "", TvIconKind.STAR, selected = isFav) {
                prefs.toggleStoreFavorite(listing.id)
                renderCatalogue()
            }
        )
        actions.add(
            DrawerActionItem(
                title = "Compatibility: API ${listing.minSdk}+ · ABIs: ${listing.supportedAbis.joinToString(", ")}",
                subtitle = listing.summary,
                icon = TvIconKind.DEVICE
            ) {}
        )

        drawerHost.showDrawer(listing.name, "${listing.packageName} · ${listing.sourceLabel}", tokens, lowRam, actions)
    }

    private fun resolveAndDownloadFromGithub(listing: StoreAppListing, repo: String) {
        val dlg = AlertDialog.Builder(this)
            .setTitle("Resolving ${listing.name}…")
            .setMessage("Checking latest compatible APK from $repo")
            .setCancelable(false)
            .show()

        ioExecutor.execute {
            val resolved = runCatching {
                ShibmaStoreCatalogue.resolveLatestGithubApk(repo, Build.SUPPORTED_ABIS, listing.assetHint)
            }.getOrNull()

            runOnUiThread {
                dlg.dismiss()
                if (resolved != null) {
                    val label = "${listing.name} ${resolved.tag}"
                    startDownloadAndVerify(label, resolved.downloadUrl, listing.expectedSha256)
                } else {
                    val fallback = listing.downloadUrl
                    if (!fallback.isNullOrBlank() && fallback.endsWith(".apk", ignoreCase = true)) {
                        startDownloadAndVerify(listing.name, fallback, listing.expectedSha256)
                    } else if (!fallback.isNullOrBlank()) {
                        Toast.makeText(this, "Could not resolve direct APK; opening release page", Toast.LENGTH_LONG).show()
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallback)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    } else {
                        Toast.makeText(this, "No compatible APK found in $repo", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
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
                ApkVerificationAndInstaller.inspectApk(this, apkFile, expectedSha256)
            }
            runOnUiThread {
                dlg.dismiss()
                result.onSuccess { report ->
                    if (report == null) {
                        Toast.makeText(this, "Downloaded file could not be parsed as an APK", Toast.LENGTH_LONG).show()
                    } else {
                        showVerificationInstallPrompt(report)
                    }
                }.onFailure { err ->
                    Toast.makeText(this, err.message ?: "Download failed", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showVerificationInstallPrompt(report: ApkVerificationReport) {
        val shaLine = when (report.sha256Matched) {
            true -> "SHA-256 Verified: MATCH"
            false -> "WARNING: SHA-256 MISMATCH!"
            null -> "SHA-256: ${report.sha256Hex.take(24)}…"
        }
        val permsText = if (report.permissions.isEmpty()) "None"
        else report.permissions.take(6).joinToString(", ") { it.substringAfterLast('.') }

        drawerHost.showDrawer(
            title = "Install ${report.packageName}?",
            subtitle = "v${report.versionName} · Cert: ${report.signatureCertSha256}\n$shaLine",
            tokens = tokens,
            lowRam = lowRam,
            items = listOf(
                DrawerActionItem("Approve & Open Android Installer", "Permissions: $permsText", TvIconKind.CHECK, selected = true) {
                    if (!ApkVerificationAndInstaller.canRequestPackageInstalls(this)) {
                        Toast.makeText(this, "Allow Unknown Apps for Shibma Launcher first", Toast.LENGTH_LONG).show()
                        ApkVerificationAndInstaller.launchUnknownSourcesSettings(this)
                    } else {
                        ApkVerificationAndInstaller.promptSystemInstall(this, report.file)
                    }
                },
                DrawerActionItem("Cancel Installation", "Nothing was modified", TvIconKind.STOCK_HOME) {}
            )
        )
    }

    private fun showLocalUsbApksDrawer() {
        val apks = ApkVerificationAndInstaller.scanLocalAndUsbApks(this)
        if (apks.isEmpty()) {
            Toast.makeText(this, "No .apk files found in Downloads or mounted USB storage", Toast.LENGTH_LONG).show()
            return
        }
        drawerHost.showDrawer(
            title = "Local & USB APKs (${apks.size})",
            subtitle = "Select an APK to inspect signatures & permissions before install",
            tokens = tokens,
            lowRam = lowRam,
            items = apks.map { file ->
                DrawerActionItem(
                    title = file.name,
                    subtitle = String.format(Locale.US, "%.2f MB · %s", file.length() / (1024f * 1024f), file.parentFile?.name ?: ""),
                    icon = TvIconKind.FILE_MANAGER
                ) {
                    val report = ApkVerificationAndInstaller.inspectApk(this, file)
                    if (report != null) showVerificationInstallPrompt(report)
                    else Toast.makeText(this, "Could not inspect ${file.name}", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun showSearchOverlay() {
        drawerHost.showTextPrompt(
            title = "Search Shibma Store",
            message = "Filter by app name, package ID, or summary",
            initialText = searchQuery,
            hint = "Search TV apps…",
            tokens = tokens,
            lowRam = lowRam,
            positiveLabel = "Search",
            neutralLabel = "Clear",
            onNeutral = {
                searchQuery = ""
                renderCatalogue()
            }
        ) { q ->
            searchQuery = q.trim()
            renderCatalogue()
        }
    }

    private fun showAddRepoOverlay() {
        drawerHost.showTextPrompt(
            title = "Trusted JSON Repositories",
            message = "Add custom JSON repo URL (active repos: ${prefs.getStoreRepoUrls().size})",
            initialText = "",
            hint = "https://example.com/shibma-repo.json",
            tokens = tokens,
            lowRam = lowRam,
            positiveLabel = "Add & Sync",
            neutralLabel = "Clear Custom",
            onNeutral = {
                prefs.getStoreRepoUrls().forEach { prefs.removeStoreRepoUrl(it) }
                refreshCustomRepos()
            }
        ) { raw ->
            val u = raw.trim()
            if (u.startsWith("http")) {
                prefs.addStoreRepoUrl(u)
                refreshCustomRepos()
            }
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
