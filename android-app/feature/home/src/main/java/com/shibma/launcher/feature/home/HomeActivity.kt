package com.shibma.launcher.feature.home

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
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
import java.util.Locale

/**
 * Full-featured Shibma Launcher Home Activity:
 * - Adaptive Legacy/Advanced Liquid Glass backdrop & surfaces
 * - 5 switchable Home Layouts (Modular, Minimal Grid, Horizontal Dock Spotlight, Full Drawer, Content Dashboard)
 * - Customizable Dashboard (Clock, Network/RAM/Storage, Optional Weather, Quick Settings, Live TV)
 * - Pinned Dock, Recently Opened Row, Custom Categories, App Search, Sorting, Rename, Hide & PIN lock
 * - Optional CARO TV Remote Air Mouse Bridge + Screensaver idle timer
 */
class HomeActivity : AppCompatActivity() {

    private lateinit var prefs: ShibmaPrefs
    private lateinit var appRepo: AppDiscoveryRepository
    private lateinit var lowRamPolicy: LowRamPolicy
    private lateinit var tokens: ThemeTokens

    private lateinit var backdropView: LiquidGlassBackdropView
    private lateinit var dashboardBar: LiquidGlassCardView
    private lateinit var clockView: TextClock
    private lateinit var statusLineView: TextView
    private lateinit var weatherView: TextView

    private lateinit var spotlightCard: LiquidGlassCardView
    private lateinit var spotlightTitleView: TextView
    private lateinit var spotlightMetaView: TextView

    private lateinit var categoryBar: LinearLayout
    private lateinit var recentHeaderView: TextView
    private lateinit var recentRecycler: RecyclerView
    private lateinit var dockHeaderView: TextView
    private lateinit var dockRecycler: RecyclerView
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
        if (event.action == KeyEvent.ACTION_UP && event.keyCode == KeyEvent.KEYCODE_MENU) {
            showQuickSettingsDialog()
            return true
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

        val rootFrame = FrameLayout(this)
        backdropView = LiquidGlassBackdropView(this)
        rootFrame.addView(backdropView)

        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(12))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        // 1. Dashboard Header
        dashboardBar = LiquidGlassCardView(this).apply {
            setCornerRadiusDp(18f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        val dashRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brandCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        clockView = TextClock(this).apply {
            format12Hour = "h:mm a · EEE, MMM d"
            format24Hour = "HH:mm · EEE, MMM d"
            textSize = 17.5f
        }
        statusLineView = TextView(this).apply { textSize = 11.5f }
        weatherView = TextView(this).apply {
            textSize = 11.5f
            visibility = View.GONE
        }
        brandCol.addView(clockView)
        brandCol.addView(statusLineView)
        brandCol.addView(weatherView)
        dashRow.addView(brandCol)

        dashRow.addView(buildDashAction("Live TV") { launchLiveTv() })
        dashRow.addView(buildDashAction("Search") { showSearchDialog() })
        dashRow.addView(buildDashAction("Sort") { showSortDialog() })
        dashRow.addView(buildDashAction("Studio") { launchWithPinIfNeeded { startActivity(Intent(this, ThemeStudioActivity::class.java)) } })
        dashRow.addView(buildDashAction("Store") { startActivity(Intent(this, ShibmaStoreActivity::class.java)) })
        dashRow.addView(buildDashAction("Quick") { showQuickSettingsDialog() })
        dashRow.addView(buildDashAction("Device") { startActivity(Intent(this, DeviceCentreActivity::class.java)) })

        dashboardBar.addView(dashRow)
        mainColumn.addView(dashboardBar)

        // 2. Spotlight Banner (used prominently in Horizontal Dock Spotlight & Content Dashboard)
        spotlightCard = LiquidGlassCardView(this).apply {
            setCornerRadiusDp(18f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
            setPadding(dp(18), dp(12), dp(18), dp(12))
            visibility = View.GONE
        }
        val spotCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        spotlightTitleView = TextView(this).apply { textSize = 18f }
        spotlightMetaView = TextView(this).apply { textSize = 12f }
        spotCol.addView(spotlightTitleView)
        spotCol.addView(spotlightMetaView)
        spotlightCard.addView(spotCol)
        mainColumn.addView(spotlightCard)

        // 3. Category Tabs Strip
        val catScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
        }
        categoryBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        catScroll.addView(categoryBar)
        mainColumn.addView(catScroll)

        // 4. Dock Row
        dockHeaderView = TextView(this).apply {
            text = "Pinned Favourites"
            textSize = 12.5f
            setPadding(dp(4), 0, 0, dp(2))
        }
        mainColumn.addView(dockHeaderView)

        val iconCache = LowRamMonitor.getOrCreateIconCache(lowRamPolicy.iconCacheSizeKb)
        val iconSz = prefs.getIconSizeMode()
        val locked = prefs.getLockedPackages()

        dockAdapter = AppTileAdapter(
            context = this,
            compactDockMode = true,
            tokens = tokens,
            lowRamMode = lowRamPolicy.enabled,
            iconSizeMode = iconSz,
            lockedPackages = locked,
            maxIconPx = lowRamPolicy.maxIconPx,
            iconCache = iconCache,
            onAppClick = { handleLaunchApp(it) },
            onAppLongClick = { showAppActionsDialog(it) },
            onAppFocused = { updateSpotlight(it) }
        )
        dockRecycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@HomeActivity, RecyclerView.HORIZONTAL, false)
            adapter = dockAdapter
            setItemViewCacheSize(lowRamPolicy.recyclerItemCacheSize)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
        }
        mainColumn.addView(dockRecycler)

        // 5. Recent Apps Row
        recentHeaderView = TextView(this).apply {
            text = "Recently Opened"
            textSize = 12.5f
            setPadding(dp(4), 0, 0, dp(2))
        }
        mainColumn.addView(recentHeaderView)

        recentAdapter = AppTileAdapter(
            context = this,
            compactDockMode = true,
            tokens = tokens,
            lowRamMode = lowRamPolicy.enabled,
            iconSizeMode = iconSz,
            lockedPackages = locked,
            maxIconPx = lowRamPolicy.maxIconPx,
            iconCache = iconCache,
            onAppClick = { handleLaunchApp(it) },
            onAppLongClick = { showAppActionsDialog(it) },
            onAppFocused = { updateSpotlight(it) }
        )
        recentRecycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@HomeActivity, RecyclerView.HORIZONTAL, false)
            adapter = recentAdapter
            setItemViewCacheSize(lowRamPolicy.recyclerItemCacheSize)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
        }
        mainColumn.addView(recentRecycler)

        // 6. All Apps Grid
        gridHeaderView = TextView(this).apply {
            text = "Applications"
            textSize = 12.5f
            setPadding(dp(4), 0, 0, dp(2))
        }
        mainColumn.addView(gridHeaderView)

        gridAdapter = AppTileAdapter(
            context = this,
            compactDockMode = false,
            tokens = tokens,
            lowRamMode = lowRamPolicy.enabled,
            iconSizeMode = iconSz,
            lockedPackages = locked,
            maxIconPx = lowRamPolicy.maxIconPx,
            iconCache = iconCache,
            onAppClick = { handleLaunchApp(it) },
            onAppLongClick = { showAppActionsDialog(it) },
            onAppFocused = { updateSpotlight(it) }
        )
        appGridRecycler = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@HomeActivity, prefs.getGridColumns())
            adapter = gridAdapter
            setItemViewCacheSize(lowRamPolicy.recyclerItemCacheSize)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        mainColumn.addView(appGridRecycler)

        rootFrame.addView(mainColumn)

        airMouseOverlay = AirMouseOverlayView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        rootFrame.addView(airMouseOverlay)
        setContentView(rootFrame)
    }

    private fun applyCurrentConfigurationToUi() {
        backdropView.applyTheme(tokens, wallpaper = decodedWallpaper, lowRamMode = lowRamPolicy.enabled)
        dashboardBar.applyTheme(tokens, lowRamPolicy.enabled)
        spotlightCard.applyTheme(tokens, lowRamPolicy.enabled)

        clockView.visibility = if (prefs.showClockSection()) View.VISIBLE else View.GONE
        clockView.typeface = tokens.fontTypeface
        clockView.setTextColor(tokens.primaryTextColor)

        statusLineView.visibility = if (prefs.showStatusMetrics()) View.VISIBLE else View.GONE
        statusLineView.setTextColor(tokens.secondaryTextColor)

        weatherView.setTextColor(tokens.accentColor)
        if (prefs.showWeatherSection()) {
            weatherView.visibility = View.VISIBLE
            weatherView.text = prefs.getCachedWeatherSummary().ifBlank { "Weather enabled · Refreshing…" }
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

    private fun updateSpotlight(entry: AppEntry) {
        spotlightTitleView.text = entry.label
        spotlightTitleView.typeface = tokens.fontTypeface
        spotlightTitleView.setTextColor(tokens.primaryTextColor)
        spotlightMetaView.text =
            "${entry.packageName} · v${entry.versionName.ifBlank { "?" }} · " +
            if (entry.isTvLeanback) "TV Leanback Ready" else "Standard App"
        spotlightMetaView.setTextColor(tokens.accentColor)
    }

    private fun rebuildCategoryChips() {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        categoryBar.removeAllViews()

        val customCats = prefs.getCustomCategories().keys.toList()
        val tabs = listOf("ALL", "FAVOURITES", "RECENT") + customCats
        tabs.forEach { tab ->
            val selected = selectedCategoryFilter == tab
            val chip = LiquidGlassCardView(this).apply {
                isFocusable = true
                isClickable = true
                setCornerRadiusDp(10f)
                applyTheme(tokens, lowRamPolicy.enabled)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(6)
                }
                setPadding(dp(11), dp(6), dp(11), dp(6))
                setOnClickListener {
                    selectedCategoryFilter = tab
                    filterAndDisplayApps()
                }
                addView(TextView(context).apply {
                    text = if (selected) "● $tab" else tab
                    textSize = 11.5f
                    setTextColor(if (selected) tokens.accentColor else tokens.primaryTextColor)
                })
            }
            categoryBar.addView(chip)
        }
    }

    private fun buildDashAction(label: String, onClick: () -> Unit): LiquidGlassCardView {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        return LiquidGlassCardView(this).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(12f)
            applyTheme(tokens, lowRamPolicy.enabled)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(6)
            }
            setPadding(dp(10), dp(7), dp(10), dp(7))
            setOnClickListener { onClick() }
            addView(TextView(context).apply {
                text = label
                textSize = 12f
                typeface = tokens.fontTypeface
                setTextColor(tokens.accentColor)
            })
        }
    }

    private fun refreshDashboardTelemetry() {
        val mem = LowRamMonitor.readSnapshot(this)
        val net = DeviceInfoProvider.readNetworkSummary(this)
        val ramLabel = if (lowRamPolicy.enabled) "Low RAM" else "Std"
        statusLineView.text =
            "${tokens.preset.displayName} • $net • ${mem.availableRamMb}/${mem.totalRamMb} MB ($ramLabel)"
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
        val searchNote = if (searchFilter.isNotBlank()) " · Filter: \"$searchFilter\"" else ""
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
        val et = EditText(this).apply {
            hint = "Enter Security PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this)
            .setTitle("PIN Required")
            .setView(et)
            .setPositiveButton("Unlock") { _, _ ->
                if (prefs.verifyPin(et.text.toString().trim())) {
                    onSuccess()
                } else {
                    Toast.makeText(this, "Incorrect PIN", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showSearchDialog() {
        val et = EditText(this).apply {
            hint = "Type app name…"
            setText(searchFilter)
        }
        AlertDialog.Builder(this)
            .setTitle("Search Installed Apps")
            .setView(et)
            .setPositiveButton("Apply") { _, _ ->
                searchFilter = et.text.toString().trim()
                filterAndDisplayApps()
            }
            .setNeutralButton("Clear") { _, _ ->
                searchFilter = ""
                filterAndDisplayApps()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showSortDialog() {
        val orders = AppSortOrder.entries
        val names = orders.map { it.displayName }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Sort Applications")
            .setItems(names) { _, idx ->
                prefs.setSortOrder(orders[idx])
                filterAndDisplayApps()
            }
            .show()
    }

    private fun showQuickSettingsDialog() {
        val options = arrayOf(
            "Check for Shibma Updates",
            "Open Shibma Theme Studio",
            "Open Shibma Store",
            "Open Application Manager",
            "Open Built-in File Manager",
            "Phone Companion (QR Transfer)",
            "Remote & Air Mouse Settings",
            "Open Shibma Device Centre",
            "Launch Screensaver Now",
            "Wi-Fi Settings",
            "Bluetooth Settings",
            "Display & Sound Settings",
            "Open Stock OEM Launcher",
            "Change Default Home App"
        )
        AlertDialog.Builder(this)
            .setTitle("Shibma Quick Settings")
            .setItems(options) { _, idx ->
                when (idx) {
                    0 -> LauncherUpdateFlow.checkAndPrompt(this, manual = true)
                    1 -> launchWithPinIfNeeded { startActivity(Intent(this, ThemeStudioActivity::class.java)) }
                    2 -> startActivity(Intent(this, ShibmaStoreActivity::class.java))
                    3 -> launchWithPinIfNeeded { startActivity(Intent(this, AppManagerActivity::class.java)) }
                    4 -> startActivity(Intent(this, FileManagerActivity::class.java))
                    5 -> startActivity(Intent(this, PhoneCompanionActivity::class.java))
                    6 -> startActivity(Intent(this, InputSettingsActivity::class.java))
                    7 -> startActivity(Intent(this, DeviceCentreActivity::class.java))
                    8 -> startActivity(Intent(this, ScreensaverActivity::class.java))
                    9 -> runCatching { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    10 -> runCatching { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    11 -> runCatching { startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    12 -> StockLauncherGuard.launchOriginalLauncher(this)
                    13 -> StockLauncherGuard.openSystemHomeChooser(this)
                }
            }
            .show()
    }

    private fun showAppActionsDialog(entry: AppEntry) {
        val isPinned = prefs.getPinnedPackages().contains(entry.packageName)
        val isLocked = prefs.getLockedPackages().contains(entry.packageName)
        val options = arrayListOf(
            if (isPinned) "Unpin from Dock" else "Pin to Dock",
            "Assign Custom Category",
            "Rename App Label",
            if (isLocked) "Unlock Parental PIN" else "Lock App with PIN",
            "Hide from Launcher",
            "Restore All Hidden Apps",
            "Open App Manager",
            "App Info",
            "Open Stock Launcher"
        )
        if (!entry.isSystemApp) options.add("Uninstall User App")

        AlertDialog.Builder(this)
            .setTitle(entry.label)
            .setItems(options.toTypedArray()) { _, which ->
                when (options[which]) {
                    "Unpin from Dock", "Pin to Dock" -> {
                        prefs.togglePinnedPackage(entry.packageName)
                        filterAndDisplayApps()
                    }
                    "Assign Custom Category" -> showAssignCategoryDialog(entry)
                    "Rename App Label" -> showRenameLabelDialog(entry)
                    "Unlock Parental PIN", "Lock App with PIN" -> {
                        prefs.toggleLockedPackage(entry.packageName)
                        filterAndDisplayApps()
                    }
                    "Hide from Launcher" -> {
                        prefs.hidePackage(entry.packageName)
                        reloadApps()
                    }
                    "Restore All Hidden Apps" -> {
                        prefs.clearHiddenPackages()
                        reloadApps()
                    }
                    "Open App Manager" -> startActivity(Intent(this, AppManagerActivity::class.java))
                    "App Info" -> runCatching {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.parse("package:${entry.packageName}")))
                    }
                    "Open Stock Launcher" -> StockLauncherGuard.launchOriginalLauncher(this)
                    "Uninstall User App" -> runCatching {
                        startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${entry.packageName}")))
                    }
                }
            }
            .show()
    }

    private fun showAssignCategoryDialog(entry: AppEntry) {
        val et = EditText(this).apply {
            hint = "Category name (e.g., Media, Games, IPTV)"
        }
        AlertDialog.Builder(this)
            .setTitle("Assign ${entry.label} to Category")
            .setView(et)
            .setPositiveButton("Assign") { _, _ ->
                val cat = et.text.toString().trim()
                if (cat.isNotBlank()) {
                    prefs.assignPackageToCategory(entry.packageName, cat)
                    rebuildCategoryChips()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showRenameLabelDialog(entry: AppEntry) {
        val et = EditText(this).apply {
            setText(entry.label)
            hint = "Leave empty to restore original name"
        }
        AlertDialog.Builder(this)
            .setTitle("Rename App Label")
            .setView(et)
            .setPositiveButton("Save") { _, _ ->
                prefs.setCustomLabel(entry.packageName, et.text.toString())
                reloadApps()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
