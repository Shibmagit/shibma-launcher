package com.shibma.launcher.feature.home

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shibma.launcher.core.design.DrawerActionItem
import com.shibma.launcher.core.design.GlassSideDrawerHost
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvGlassUi
import com.shibma.launcher.core.design.TvIconKind
import com.shibma.launcher.core.design.WallpaperDecoder
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.AppDiscoveryRepository
import com.shibma.launcher.core.system.AppEntry
import com.shibma.launcher.core.system.AppSortOrder
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.HomeLayoutMode
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.LowRamPolicy
import com.shibma.launcher.core.system.ShibmaPrefs
import com.shibma.launcher.core.system.StockLauncherGuard
import com.shibma.launcher.core.system.WeatherRepository
import com.shibma.launcher.feature.devicentre.DeviceCentreActivity
import com.shibma.launcher.feature.devicentre.FileManagerActivity
import com.shibma.launcher.feature.devicentre.PhoneCompanionActivity
import com.shibma.launcher.feature.remote.AirMouseOverlayView
import com.shibma.launcher.feature.remote.CaroBridgeServer
import com.shibma.launcher.feature.remote.CaroInputPacket
import com.shibma.launcher.feature.remote.InputSettingsActivity
import com.shibma.launcher.feature.remote.PointerConfig
import com.shibma.launcher.feature.remote.PointerTheme
import com.shibma.launcher.feature.remote.ShibmaAirMouseAccessibilityService
import com.shibma.launcher.feature.store.LauncherUpdateFlow
import com.shibma.launcher.feature.store.ShibmaStoreActivity
import com.shibma.launcher.feature.studio.ThemeStudioActivity

/**
 * Shibma Launcher v1.1.0 Home Experience:
 * - Cinematic 10-foot header + Glass icon pill dock (Live TV, Search, Sort, Store, Studio, Quick Settings)
 * - Widescreen 16:9 Android TV Banner & Brand-tinted Liquid Glass shelves/grid
 * - Reactive background aura shifting smoothly with focused app brand color
 * - Zero plain OS popups: sleek GlassSideDrawerHost for Quick Settings, App Options, Search & Sort
 */
class HomeActivity : AppCompatActivity() {

    private lateinit var prefs: ShibmaPrefs
    private lateinit var appRepo: AppDiscoveryRepository
    private lateinit var lowRamPolicy: LowRamPolicy
    private lateinit var tokens: ThemeTokens

    private lateinit var rootFrame: FrameLayout
    private lateinit var contentLayer: LinearLayout
    private lateinit var backdropView: LiquidGlassBackdropView
    private lateinit var drawerHost: GlassSideDrawerHost

    private lateinit var clockView: TextClock
    private lateinit var dateView: TextClock
    private lateinit var statusPillView: TextView
    private lateinit var weatherView: TextView
    private lateinit var topActionsRow: LinearLayout

    private lateinit var spotlightCard: LiquidGlassCardView
    private lateinit var spotlightTitleView: TextView
    private lateinit var spotlightMetaView: TextView

    private lateinit var categoryBar: LinearLayout
    private lateinit var dockHeaderView: TextView
    private lateinit var dockRecycler: RecyclerView
    private lateinit var recentHeaderView: TextView
    private lateinit var recentRecycler: RecyclerView
    private lateinit var gridHeaderView: TextView
    private lateinit var appGridRecycler: RecyclerView
    private lateinit var airMouseOverlay: AirMouseOverlayView

    private var dockAdapter: AppTileAdapter? = null
    private var recentAdapter: AppTileAdapter? = null
    private var gridAdapter: AppTileAdapter? = null

    private var allDiscoveredApps: List<AppEntry> = emptyList()
    private var selectedCategoryFilter: String = "ALL"
    private var searchFilter: String = ""
    private var decodedWallpaper: Bitmap? = null

    private var caroBridgeServer: CaroBridgeServer? = null
    private val idleHandler = Handler(Looper.getMainLooper())
    private val screensaverRunnable = Runnable {
        if (!isFinishing) {
            startActivity(Intent(this, ScreensaverActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = ShibmaPrefs(this)
        appRepo = AppDiscoveryRepository(this)
        loadResolvedThemeAndPolicy()
        buildUi()
        applyCurrentConfigurationToUi()
        reloadApps()
        LauncherUpdateFlow.checkAndPrompt(this, manual = false)
    }

    override fun onResume() {
        super.onResume()
        loadResolvedThemeAndPolicy()
        applyCurrentConfigurationToUi()
        refreshDashboardTelemetry()
        reloadApps()
        startOrStopCaroBridge()
        resetScreensaverTimer()
    }

    override fun onPause() {
        idleHandler.removeCallbacks(screensaverRunnable)
        caroBridgeServer?.close()
        caroBridgeServer = null
        super.onPause()
    }

    override fun onDestroy() {
        dockAdapter?.shutdown()
        recentAdapter?.shutdown()
        gridAdapter?.shutdown()
        caroBridgeServer?.close()
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        resetScreensaverTimer()
        if (event.action == KeyEvent.ACTION_UP) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK && drawerHost.isOpen()) {
                drawerHost.dismiss()
                return true
            }
            if (event.keyCode == KeyEvent.KEYCODE_MENU) {
                if (drawerHost.isOpen()) drawerHost.dismiss() else showQuickSettingsDrawer()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        resetScreensaverTimer()
        if (::airMouseOverlay.isInitialized) {
            airMouseOverlay.onGenericPointerMove(ev)
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun loadResolvedThemeAndPolicy() {
        val snap = LowRamMonitor.readSnapshot(this)
        val lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        lowRamPolicy = LowRamMonitor.policyFor(lowRam)
        val cfg = prefs.getThemeConfig()

        decodedWallpaper = if (cfg.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && !cfg.customWallpaperUri.isNullOrBlank()) {
            WallpaperDecoder.decodeSampled(this, cfg.customWallpaperUri!!, 1280, 720)
        } else {
            null
        }
        val domColor = decodedWallpaper?.let { WallpaperDecoder.extractDominantColor(it) }
        tokens = ThemeEngine.resolve(cfg, wallpaperDominantColor = domColor, lowRamMode = lowRamPolicy.enabled)
    }

    private fun buildUi() {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        rootFrame = FrameLayout(this)
        backdropView = LiquidGlassBackdropView(this)
        rootFrame.addView(backdropView)

        contentLayer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(26), dp(18), dp(26), dp(8))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        // 1. Clean Cinematic Header (Left: Big Light Clock & Status | Right: Glass Pill Bar)
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }

        val clockCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(18)
            }
        }
        val timeDateLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        clockView = TextClock(this).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            textSize = 28f
        }
        dateView = TextClock(this).apply {
            format12Hour = "  a · EEE, MMM d"
            format24Hour = "  EEE, MMM d"
            textSize = 12f
            setPadding(dp(4), 0, 0, dp(4))
        }
        timeDateLine.addView(clockView)
        timeDateLine.addView(dateView)

        statusPillView = TextView(this).apply { textSize = 11.5f }
        weatherView = TextView(this).apply {
            textSize = 11.5f
            visibility = View.GONE
        }
        clockCol.addView(timeDateLine)
        clockCol.addView(statusPillView)
        clockCol.addView(weatherView)
        headerRow.addView(clockCol)

        val actionsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        topActionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
        }
        actionsScroll.addView(topActionsRow)
        headerRow.addView(actionsScroll)
        contentLayer.addView(headerRow)

        // Scrollable Body holding Spotlight, Categories, Shelves & Widescreen App Grid
        val bodyScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val bodyCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // 2. Focused App Hero Spotlight Card
        spotlightCard = LiquidGlassCardView(this).apply {
            setCornerRadiusDp(20f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
            setPadding(dp(20), dp(14), dp(20), dp(14))
        }
        val spotRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val spotTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        spotlightTitleView = TextView(this).apply {
            text = "Shibma Launcher"
            textSize = 19f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        spotlightMetaView = TextView(this).apply {
            text = "Press OK to launch · Long-press OK for app options · Menu for Quick Settings"
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        spotTextCol.addView(spotlightTitleView)
        spotTextCol.addView(spotlightMetaView)
        spotRow.addView(spotTextCol)
        spotlightCard.addView(spotRow)
        bodyCol.addView(spotlightCard)

        // 3. Category Pills
        val catScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        categoryBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        catScroll.addView(categoryBar)
        bodyCol.addView(catScroll)

        // 4. Shelves + Grid
        val iconCache = LowRamMonitor.getOrCreateIconCache(lowRamPolicy.iconCacheSizeKb)
        val bannerCache = LowRamMonitor.getOrCreateBannerCache(lowRamPolicy.iconCacheSizeKb)
        val iconSz = prefs.getIconSizeMode()
        val locked = prefs.getLockedPackages()

        dockHeaderView = TextView(this).apply {
            text = "★ Pinned Favourites"
            textSize = 14f
            setPadding(dp(4), dp(2), 0, dp(4))
        }
        bodyCol.addView(dockHeaderView)

        dockAdapter = AppTileAdapter(
            context = this,
            appRepo = appRepo,
            compactDockMode = true,
            tokens = tokens,
            lowRamMode = lowRamPolicy.enabled,
            iconSizeMode = iconSz,
            lockedPackages = locked,
            maxIconPx = lowRamPolicy.maxIconPx,
            iconCache = iconCache,
            bannerCache = bannerCache,
            onAppClick = { handleLaunchApp(it) },
            onAppLongClick = { showAppActionsDrawer(it) },
            onAppFocused = { app, brand -> onTileFocused(app, brand) }
        )
        dockRecycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@HomeActivity, RecyclerView.HORIZONTAL, false)
            adapter = dockAdapter
            isNestedScrollingEnabled = false
            setItemViewCacheSize(lowRamPolicy.recyclerItemCacheSize)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        bodyCol.addView(dockRecycler)

        recentHeaderView = TextView(this).apply {
            text = "Recently Opened"
            textSize = 14f
            setPadding(dp(4), dp(2), 0, dp(4))
        }
        bodyCol.addView(recentHeaderView)

        recentAdapter = AppTileAdapter(
            context = this,
            appRepo = appRepo,
            compactDockMode = true,
            tokens = tokens,
            lowRamMode = lowRamPolicy.enabled,
            iconSizeMode = iconSz,
            lockedPackages = locked,
            maxIconPx = lowRamPolicy.maxIconPx,
            iconCache = iconCache,
            bannerCache = bannerCache,
            onAppClick = { handleLaunchApp(it) },
            onAppLongClick = { showAppActionsDrawer(it) },
            onAppFocused = { app, brand -> onTileFocused(app, brand) }
        )
        recentRecycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@HomeActivity, RecyclerView.HORIZONTAL, false)
            adapter = recentAdapter
            isNestedScrollingEnabled = false
            setItemViewCacheSize(lowRamPolicy.recyclerItemCacheSize)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        bodyCol.addView(recentRecycler)

        gridHeaderView = TextView(this).apply {
            text = "All Applications"
            textSize = 14f
            setPadding(dp(4), dp(2), 0, dp(4))
        }
        bodyCol.addView(gridHeaderView)

        gridAdapter = AppTileAdapter(
            context = this,
            appRepo = appRepo,
            compactDockMode = false,
            tokens = tokens,
            lowRamMode = lowRamPolicy.enabled,
            iconSizeMode = iconSz,
            lockedPackages = locked,
            maxIconPx = lowRamPolicy.maxIconPx,
            iconCache = iconCache,
            bannerCache = bannerCache,
            onAppClick = { handleLaunchApp(it) },
            onAppLongClick = { showAppActionsDrawer(it) },
            onAppFocused = { app, brand -> onTileFocused(app, brand) }
        )
        appGridRecycler = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@HomeActivity, prefs.getGridColumns())
            adapter = gridAdapter
            isNestedScrollingEnabled = false
            setItemViewCacheSize(lowRamPolicy.recyclerItemCacheSize)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        bodyCol.addView(appGridRecycler)

        bodyScroll.addView(bodyCol)
        contentLayer.addView(bodyScroll)
        rootFrame.addView(contentLayer)

        drawerHost = GlassSideDrawerHost(rootFrame, contentLayer)

        airMouseOverlay = AirMouseOverlayView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        rootFrame.addView(airMouseOverlay)
        setContentView(rootFrame)
    }

    private fun applyCurrentConfigurationToUi() {
        backdropView.applyTheme(tokens, wallpaper = decodedWallpaper, lowRamMode = lowRamPolicy.enabled)
        spotlightCard.applyTheme(tokens, lowRamPolicy.enabled)

        val boldFont = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
        clockView.visibility = if (prefs.showClockSection()) View.VISIBLE else View.GONE
        dateView.visibility = clockView.visibility
        clockView.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        clockView.setTextColor(tokens.primaryTextColor)
        dateView.typeface = tokens.fontTypeface
        dateView.setTextColor(tokens.secondaryTextColor)

        statusPillView.visibility = if (prefs.showStatusMetrics()) View.VISIBLE else View.GONE
        statusPillView.setTextColor(tokens.secondaryTextColor)

        weatherView.setTextColor(tokens.accentColor)
        if (prefs.showWeatherSection()) {
            weatherView.visibility = View.VISIBLE
            weatherView.text = prefs.getCachedWeatherSummary().ifBlank { "Weather loading…" }
            if (!lowRamPolicy.enabled) {
                WeatherRepository.fetchWeatherAsync(prefs.getWeatherCity()) { summary ->
                    if (!summary.isNullOrBlank()) {
                        prefs.setCachedWeatherSummary(summary)
                        runOnUiThread { weatherView.text = "Weather: $summary" }
                    }
                }
            }
        } else {
            weatherView.visibility = View.GONE
        }

        dockHeaderView.typeface = boldFont
        dockHeaderView.setTextColor(tokens.primaryTextColor)
        recentHeaderView.typeface = boldFont
        recentHeaderView.setTextColor(tokens.primaryTextColor)
        gridHeaderView.typeface = boldFont
        gridHeaderView.setTextColor(tokens.primaryTextColor)

        rebuildTopActionPills()

        val cols = prefs.getGridColumns()
        val gm = appGridRecycler.layoutManager as? GridLayoutManager
        if (gm != null && gm.spanCount != cols) gm.spanCount = cols

        val iconSz = prefs.getIconSizeMode()
        val locked = prefs.getLockedPackages()
        dockAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, iconSz, locked)
        recentAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, iconSz, locked)
        gridAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, iconSz, locked)

        val pStyle = runCatching { PointerTheme.valueOf(prefs.getPointerStyle()) }.getOrDefault(PointerTheme.PRISM)
        airMouseOverlay.updateConfig(
            PointerConfig(
                enabled = prefs.isAirMouseEnabled(),
                theme = pStyle,
                sizeDp = prefs.getPointerSizeDp(),
                speedScale = prefs.getPointerSpeed(),
                autoHideDelayMs = prefs.getPointerAutoHideSec() * 1000L,
                customColor = tokens.accentColor
            )
        )

        rebuildCategoryChips()
        updateLayoutModeVisibility()
    }

    private fun rebuildTopActionPills() {
        topActionsRow.removeAllViews()
        topActionsRow.addView(TvGlassUi.makeIconPill(this, "Live TV", TvIconKind.LIVE_TV, tokens, lowRamPolicy.enabled, highlighted = true) {
            launchLiveTv()
        })
        topActionsRow.addView(TvGlassUi.makeIconPill(this, "Search", TvIconKind.SEARCH, tokens, lowRamPolicy.enabled) {
            showSearchOverlay()
        })
        topActionsRow.addView(TvGlassUi.makeIconPill(this, "Sort", TvIconKind.SORT, tokens, lowRamPolicy.enabled) {
            showSortDrawer()
        })
        topActionsRow.addView(TvGlassUi.makeIconPill(this, "Store", TvIconKind.STORE, tokens, lowRamPolicy.enabled) {
            startActivity(Intent(this, ShibmaStoreActivity::class.java))
        })
        topActionsRow.addView(TvGlassUi.makeIconPill(this, "Studio", TvIconKind.STUDIO, tokens, lowRamPolicy.enabled) {
            launchWithPinIfNeeded { startActivity(Intent(this, ThemeStudioActivity::class.java)) }
        })
        topActionsRow.addView(TvGlassUi.makeIconPill(this, "Settings", TvIconKind.QUICK_SETTINGS, tokens, lowRamPolicy.enabled) {
            showQuickSettingsDrawer()
        })
    }

    private fun updateLayoutModeVisibility() {
        val layout = prefs.getLayoutMode()
        spotlightCard.visibility = if (layout == HomeLayoutMode.HORIZONTAL_DOCK || layout == HomeLayoutMode.CONTENT_DASHBOARD) {
            View.VISIBLE
        } else {
            View.GONE
        }
        val showDock = prefs.showDockSection() && layout != HomeLayoutMode.MINIMAL_GRID && layout != HomeLayoutMode.FULL_DRAWER
        val showRecent = prefs.showRecentRow() && (layout == HomeLayoutMode.MODULAR || layout == HomeLayoutMode.CONTENT_DASHBOARD)
        val showGrid = layout != HomeLayoutMode.HORIZONTAL_DOCK

        dockHeaderView.visibility = if (showDock && (dockAdapter?.itemCount ?: 0) > 0) View.VISIBLE else View.GONE
        dockRecycler.visibility = dockHeaderView.visibility
        recentHeaderView.visibility = if (showRecent && (recentAdapter?.itemCount ?: 0) > 0) View.VISIBLE else View.GONE
        recentRecycler.visibility = recentHeaderView.visibility
        gridHeaderView.visibility = if (showGrid) View.VISIBLE else View.GONE
        appGridRecycler.visibility = if (showGrid) View.VISIBLE else View.GONE
    }

    private fun onTileFocused(entry: AppEntry, brandColor: Int?) {
        if (brandColor != null) {
            backdropView.setReactiveFocusAccent(brandColor, lowRamPolicy.enabled)
            spotlightCard.setBrandTintColor(brandColor)
        }
        spotlightTitleView.text = entry.label
        spotlightTitleView.typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
        spotlightTitleView.setTextColor(tokens.primaryTextColor)
        val tvTag = if (entry.isTvLeanback) "Android TV Banner" else "App"
        spotlightMetaView.text =
            "${entry.packageName} · v${entry.versionName.ifBlank { "?" }} · $tvTag · Hold OK to manage"
        spotlightMetaView.setTextColor(tokens.secondaryTextColor)
    }

    private fun rebuildCategoryChips() {
        categoryBar.removeAllViews()
        val customCats = prefs.getCustomCategories().keys.toList()
        val tabs = listOf("ALL", "FAVOURITES", "RECENT") + customCats
        tabs.forEach { tab ->
            val selected = selectedCategoryFilter == tab
            categoryBar.addView(
                TvGlassUi.makeIconPill(
                    context = this,
                    label = tab,
                    iconKind = if (tab == "FAVOURITES") TvIconKind.STAR else null,
                    tokens = tokens,
                    lowRam = lowRamPolicy.enabled,
                    highlighted = selected
                ) {
                    selectedCategoryFilter = tab
                    rebuildCategoryChips()
                    filterAndDisplayApps()
                }
            )
        }
    }

    private fun refreshDashboardTelemetry() {
        val mem = LowRamMonitor.readSnapshot(this)
        val net = DeviceInfoProvider.readNetworkSummary(this)
        val ramMode = if (lowRamPolicy.enabled) "Low RAM Optimized" else "Standard"
        statusPillView.text =
            "$net · ${mem.availableRamMb}/${mem.totalRamMb} MB Free ($ramMode) · ${tokens.preset.displayName}"
    }

    private fun reloadApps() {
        appRepo.loadInstalledAppsAsync(
            hiddenPackages = prefs.getHiddenPackages(),
            customLabels = prefs.getCustomLabels(),
            includeHidden = false
        ) { discovered ->
            runOnUiThread {
                allDiscoveredApps = discovered
                filterAndDisplayApps()
            }
        }
    }

    private fun filterAndDisplayApps() {
        val pinned = prefs.getPinnedPackages()
        val recentOrder = prefs.getRecentPackages()
        val customCats = prefs.getCustomCategories()

        val dockList = allDiscoveredApps.filter { it.packageName in pinned }
        dockAdapter?.submitList(dockList)

        val recentList = recentOrder.mapNotNull { pkg -> allDiscoveredApps.firstOrNull { it.packageName == pkg } }
        recentAdapter?.submitList(recentList)

        val catFiltered = when (selectedCategoryFilter) {
            "ALL" -> allDiscoveredApps
            "FAVOURITES" -> dockList
            "RECENT" -> recentList
            else -> {
                val pkgs = customCats[selectedCategoryFilter].orEmpty()
                allDiscoveredApps.filter { it.packageName in pkgs }
            }
        }

        val queryFiltered = if (searchFilter.isBlank()) {
            catFiltered
        } else {
            catFiltered.filter {
                it.label.contains(searchFilter, true) || it.packageName.contains(searchFilter, true)
            }
        }

        val sorted = when (prefs.getSortOrder()) {
            AppSortOrder.NAME_ASC -> queryFiltered.sortedBy { it.label.lowercase() }
            AppSortOrder.NAME_DESC -> queryFiltered.sortedByDescending { it.label.lowercase() }
            AppSortOrder.RECENTLY_USED -> {
                val rank = recentOrder.withIndex().associate { it.value to it.index }
                queryFiltered.sortedBy { rank[it.packageName] ?: Int.MAX_VALUE }
            }
            AppSortOrder.RECENTLY_INSTALLED -> queryFiltered.sortedByDescending { it.firstInstallTime }
        }

        gridAdapter?.submitList(sorted)
        val searchNote = if (searchFilter.isNotBlank()) " · Filtered: \"$searchFilter\"" else ""
        gridHeaderView.text = "Applications (${sorted.size}) · ${prefs.getSortOrder().displayName}$searchNote"
        updateLayoutModeVisibility()
    }

    private fun startOrStopCaroBridge() {
        caroBridgeServer?.close()
        caroBridgeServer = null
        if (!prefs.isCaroBridgeEnabled()) return
        val port = prefs.getCaroBridgePort()
        caroBridgeServer = CaroBridgeServer(port) { pkt -> handleIncomingCaroPacket(pkt) }.also {
            it.start()
        }
    }

    private fun handleIncomingCaroPacket(packet: CaroInputPacket) {
        resetScreensaverTimer()
        if (packet.dx != 0f || packet.dy != 0f) {
            airMouseOverlay.applyInputPacket(packet)
        }
        if (packet.primaryClick) {
            val pos = airMouseOverlay.currentPosition() ?: return
            val handledGlobally = ShibmaAirMouseAccessibilityService.instance?.performTap(pos.first, pos.second) == true
            if (!handledGlobally) {
                val now = SystemClock.uptimeMillis()
                val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, pos.first, pos.second, 0)
                val up = MotionEvent.obtain(now, now + 35L, MotionEvent.ACTION_UP, pos.first, pos.second, 0)
                window.decorView.dispatchTouchEvent(down)
                window.decorView.dispatchTouchEvent(up)
                down.recycle()
                up.recycle()
            }
        }
    }

    private fun resetScreensaverTimer() {
        idleHandler.removeCallbacks(screensaverRunnable)
        val mins = prefs.getScreensaverDelayMinutes()
        if (mins > 0) {
            idleHandler.postDelayed(screensaverRunnable, mins * 60_000L)
        }
    }

    private fun launchLiveTv() {
        val intent = appRepo.findLiveTvIntent()
        if (intent != null) {
            runCatching { startActivity(intent) }.onFailure {
                Toast.makeText(this, "Unable to open Live TV activity", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "No vendor Live TV package found; use Stock Launcher from Quick Settings", Toast.LENGTH_LONG).show()
        }
    }

    private fun handleLaunchApp(entry: AppEntry) {
        val isLocked = entry.packageName in prefs.getLockedPackages()
        val action: () -> Unit = {
            prefs.recordAppLaunched(entry.packageName)
            runCatching { startActivity(entry.buildLaunchIntent()) }.onFailure {
                Toast.makeText(this, "Cannot launch ${entry.label}", Toast.LENGTH_SHORT).show()
            }
            Unit
        }
        if (isLocked && prefs.hasPinLock()) {
            promptPinAndRun(action)
        } else {
            action()
        }
    }

    private fun launchWithPinIfNeeded(action: () -> Unit) {
        if (prefs.hasPinLock()) promptPinAndRun(action) else action()
    }

    private fun promptPinAndRun(onSuccess: () -> Unit) {
        drawerHost.showTextPrompt(
            title = "Parental / Security PIN",
            message = "Enter your Shibma PIN to unlock",
            initialText = "",
            hint = "Enter PIN",
            isPassword = true,
            tokens = tokens,
            lowRam = lowRamPolicy.enabled,
            positiveLabel = "Unlock"
        ) { raw ->
            if (prefs.verifyPin(raw.trim())) {
                onSuccess()
            } else {
                Toast.makeText(this, "Incorrect PIN", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showSearchOverlay() {
        drawerHost.showTextPrompt(
            title = "Search Applications",
            message = "Filter apps by name or package ID",
            initialText = searchFilter,
            hint = "e.g., YouTube, Kodi, VLC…",
            tokens = tokens,
            lowRam = lowRamPolicy.enabled,
            positiveLabel = "Search",
            neutralLabel = "Clear",
            onNeutral = {
                searchFilter = ""
                filterAndDisplayApps()
            }
        ) { q ->
            searchFilter = q.trim()
            filterAndDisplayApps()
        }
    }

    private fun showSortDrawer() {
        val current = prefs.getSortOrder()
        drawerHost.showDrawer(
            title = "Sort Applications",
            subtitle = "Choose how apps are ordered in your grid",
            tokens = tokens,
            lowRam = lowRamPolicy.enabled,
            items = AppSortOrder.entries.map { order ->
                DrawerActionItem(
                    title = order.displayName,
                    icon = TvIconKind.SORT,
                    selected = order == current
                ) {
                    prefs.setSortOrder(order)
                    filterAndDisplayApps()
                }
            }
        )
    }

    private fun showQuickSettingsDrawer() {
        val mem = LowRamMonitor.readSnapshot(this)
        val net = DeviceInfoProvider.readNetworkSummary(this)
        drawerHost.showDrawer(
            title = "Shibma Quick Settings",
            subtitle = "$net · ${mem.availableRamMb}/${mem.totalRamMb} MB Free RAM",
            tokens = tokens,
            lowRam = lowRamPolicy.enabled,
            items = listOf(
                DrawerActionItem("Shibma Theme Studio", "Themes, 12 Liquid Glass optics sliders, wallpapers & backup", TvIconKind.STUDIO) {
                    launchWithPinIfNeeded { startActivity(Intent(this, ThemeStudioActivity::class.java)) }
                },
                DrawerActionItem("Shibma Store", "Curated TV catalogue, repos, SHA-256 & USB APKs", TvIconKind.STORE) {
                    startActivity(Intent(this, ShibmaStoreActivity::class.java))
                },
                DrawerActionItem("Application Manager", "Versions, APK size, hide/restore, lock & uninstall", TvIconKind.APPS_GRID) {
                    launchWithPinIfNeeded { startActivity(Intent(this, AppManagerActivity::class.java)) }
                },
                DrawerActionItem("Device Centre", "RAM, USB mounts, local IP, diagnostics & telemetry", TvIconKind.DEVICE) {
                    startActivity(Intent(this, DeviceCentreActivity::class.java))
                },
                DrawerActionItem("Built-in File Manager", "Internal & USB storage, wallpapers & APK installs", TvIconKind.FILE_MANAGER) {
                    startActivity(Intent(this, FileManagerActivity::class.java))
                },
                DrawerActionItem("Phone Companion (QR)", "Transfer APKs, wallpapers & backups over Wi-Fi", TvIconKind.PHONE_QR) {
                    startActivity(Intent(this, PhoneCompanionActivity::class.java))
                },
                DrawerActionItem("Remote & Air Mouse", "Prism/Dot cursor settings & CARO UDP bridge", TvIconKind.REMOTE) {
                    startActivity(Intent(this, InputSettingsActivity::class.java))
                },
                DrawerActionItem("Check for Shibma Updates", "Query GitHub Releases & verify release certificate", TvIconKind.UPDATE) {
                    LauncherUpdateFlow.checkAndPrompt(this, manual = true)
                },
                DrawerActionItem("Screensaver / Ambient Mode", "Start digital clock & wallpaper mode now", TvIconKind.SCREENSAVER) {
                    startActivity(Intent(this, ScreensaverActivity::class.java))
                },
                DrawerActionItem("Wi-Fi Settings", "Open system wireless settings", TvIconKind.WIFI) {
                    runCatching { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
                DrawerActionItem("Bluetooth Settings", "Manage paired remotes & audio devices", TvIconKind.BLUETOOTH) {
                    runCatching { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
                DrawerActionItem("Display & Resolution", "Open Android display preferences", TvIconKind.DISPLAY) {
                    runCatching { startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
                DrawerActionItem("Open Stock OEM Launcher", "Switch directly to box's original launcher", TvIconKind.STOCK_HOME) {
                    StockLauncherGuard.launchOriginalLauncher(this)
                },
                DrawerActionItem("Change Default Home App", "Restore stock launcher as Android Home", TvIconKind.STOCK_HOME) {
                    StockLauncherGuard.openSystemHomeChooser(this)
                }
            )
        )
    }

    private fun showAppActionsDrawer(entry: AppEntry) {
        val isPinned = prefs.getPinnedPackages().contains(entry.packageName)
        val isLocked = prefs.getLockedPackages().contains(entry.packageName)

        val list = arrayListOf(
            DrawerActionItem(if (isPinned) "Unpin from Favourites" else "Pin to Favourites Dock", "Quick access shelf on Home", TvIconKind.STAR, selected = isPinned) {
                prefs.togglePinnedPackage(entry.packageName)
                filterAndDisplayApps()
            },
            DrawerActionItem("Assign Custom Category", "Group into custom Home tabs", TvIconKind.APPS_GRID) {
                showAssignCategoryPrompt(entry)
            },
            DrawerActionItem("Rename App Label", "Customize display title on Home", TvIconKind.STUDIO) {
                showRenameLabelPrompt(entry)
            },
            DrawerActionItem(if (isLocked) "Remove Parental PIN Lock" else "Lock App with PIN", "Require PIN before launching", TvIconKind.LOCK, selected = isLocked) {
                prefs.toggleLockedPackage(entry.packageName)
                filterAndDisplayApps()
            },
            DrawerActionItem("Hide from Home Screen", "Can be restored anytime in App Manager", TvIconKind.DEVICE) {
                prefs.hidePackage(entry.packageName)
                reloadApps()
            },
            DrawerActionItem("Restore All Hidden Apps", "Unhide previously hidden apps", TvIconKind.CHECK) {
                prefs.clearHiddenPackages()
                reloadApps()
            },
            DrawerActionItem("Open App Manager", "Inspect all apps, sizes & system locks", TvIconKind.APPS_GRID) {
                startActivity(Intent(this, AppManagerActivity::class.java))
            },
            DrawerActionItem("App Info & Storage", "Permissions, cache & force stop in Android Settings", TvIconKind.DEVICE) {
                runCatching {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.parse("package:${entry.packageName}")))
                }
            },
            DrawerActionItem("Open Stock Launcher", "Preserve OEM box environment", TvIconKind.STOCK_HOME) {
                StockLauncherGuard.launchOriginalLauncher(this)
            }
        )
        if (!entry.isSystemApp) {
            list.add(
                DrawerActionItem("Uninstall User App", "Removes third-party app safely", TvIconKind.UPDATE, destructive = true) {
                    runCatching {
                        startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${entry.packageName}")))
                    }
                }
            )
        }

        drawerHost.showDrawer(
            title = entry.label,
            subtitle = "${entry.packageName} · v${entry.versionName.ifBlank { "?" }}",
            tokens = tokens,
            lowRam = lowRamPolicy.enabled,
            items = list
        )
    }

    private fun showAssignCategoryPrompt(entry: AppEntry) {
        drawerHost.showTextPrompt(
            title = "Assign Category",
            message = "Enter a category tab name for ${entry.label}",
            initialText = "",
            hint = "e.g., Streaming, Media, Games",
            tokens = tokens,
            lowRam = lowRamPolicy.enabled,
            positiveLabel = "Assign"
        ) { raw ->
            val cat = raw.trim()
            if (cat.isNotBlank()) {
                prefs.assignPackageToCategory(entry.packageName, cat)
                rebuildCategoryChips()
            }
        }
    }

    private fun showRenameLabelPrompt(entry: AppEntry) {
        drawerHost.showTextPrompt(
            title = "Rename Application",
            message = "Leave blank to restore original app name",
            initialText = entry.label,
            hint = "Custom display label",
            tokens = tokens,
            lowRam = lowRamPolicy.enabled,
            positiveLabel = "Save"
        ) { raw ->
            prefs.setCustomLabel(entry.packageName, raw)
            reloadApps()
        }
    }
}
