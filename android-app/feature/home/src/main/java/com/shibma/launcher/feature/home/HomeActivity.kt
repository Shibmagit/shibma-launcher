package com.shibma.launcher.feature.home

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shibma.launcher.core.design.DrawerActionItem
import com.shibma.launcher.core.design.GlassSegmentedNavBar
import com.shibma.launcher.core.design.GlassSideDrawerHost
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.NavTabItem
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvFocusGlideOverlay
import com.shibma.launcher.core.design.TvGlassUi
import com.shibma.launcher.core.design.TvIconKind
import com.shibma.launcher.core.design.TvTransitions
import com.shibma.launcher.core.design.TvVectorDrawable
import com.shibma.launcher.core.design.WallpaperDecoder
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.AppDiscoveryRepository
import com.shibma.launcher.core.system.AppEntry
import com.shibma.launcher.core.system.AppSortOrder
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
 * Shibma Launcher v1.2.0 — Apple tvOS Liquid Glass Home Experience:
 * - Centered floating GlassSegmentedNavBar capsule with gliding active highlight
 * - Panoramic Top Shelf Hero Showcase synced smoothly to the focused app's artwork & brand glow
 * - 16:9 widescreen poster cards + zero-RAM TvFocusGlideOverlay tracking across menus & grids
 * - Slide-over Apple TV Control Center, Aerial Screensaver, App Folders, & Top Shelf Reordering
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
    private lateinit var focusOverlay: TvFocusGlideOverlay

    private lateinit var brandBadgeView: TextView
    private lateinit var weatherInlineView: TextView
    private lateinit var navCapsule: GlassSegmentedNavBar
    private lateinit var clockView: TextClock
    private lateinit var rightUtilsRow: LinearLayout

    private lateinit var heroShowcaseStage: LinearLayout
    private lateinit var heroEyebrowView: TextView
    private lateinit var heroTitleView: TextView
    private lateinit var heroMetaView: TextView
    private lateinit var heroLaunchBtn: LiquidGlassCardView
    private lateinit var heroOptionsBtn: LiquidGlassCardView
    private lateinit var heroAmbientBtn: LiquidGlassCardView
    private lateinit var heroPreviewCard: LiquidGlassCardView
    private lateinit var heroPreviewMeshBg: View
    private lateinit var heroPreviewBanner: ImageView
    private lateinit var heroPreviewIcon: ImageView
    private var focusedHeroApp: AppEntry? = null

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
    private var selectedNavSection: String = "HOME"
    private var selectedCategoryFilter: String = "ALL"
    private var searchFilter: String = ""
    private var decodedWallpaper: Bitmap? = null

    private val navTabs = listOf(
        NavTabItem("HOME", "Home", TvIconKind.HOME),
        NavTabItem("APPS", "Apps", TvIconKind.APPS_GRID),
        NavTabItem("LIVE_TV", "Live TV", TvIconKind.LIVE_TV),
        NavTabItem("STORE", "Store", TvIconKind.STORE),
        NavTabItem("STUDIO", "Studio", TvIconKind.STUDIO),
        NavTabItem("TOOLS", "Tools", TvIconKind.DEVICE)
    )

    private var caroBridgeServer: CaroBridgeServer? = null
    private val idleHandler = Handler(Looper.getMainLooper())
    private val screensaverRunnable = Runnable {
        if (!isFinishing) {
            TvTransitions.startActivitySmooth(this, Intent(this, ScreensaverActivity::class.java))
        }
    }
    private val sleepTimerRunnable = object : Runnable {
        override fun run() {
            if (isFinishing) return
            if (prefs.isSleepTimerExpired()) {
                prefs.clearSleepTimer()
                TvTransitions.startActivitySmooth(this@HomeActivity, Intent(this@HomeActivity, ScreensaverActivity::class.java))
                return
            }
            if (prefs.getSleepTimerRemainingMinutes() > 0) {
                idleHandler.postDelayed(this, 15_000L)
            }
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
        reloadApps()
        startOrStopCaroBridge()
        resetScreensaverTimer()
        scheduleSleepTimerTick()
    }

    override fun onPause() {
        idleHandler.removeCallbacks(screensaverRunnable)
        idleHandler.removeCallbacks(sleepTimerRunnable)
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
                if (drawerHost.isOpen()) drawerHost.dismiss() else openControlCenter()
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
            clipChildren = false
            clipToPadding = false
            setPadding(dp(24), dp(14), dp(24), dp(8))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        // 1. Apple TV Top Floating Chrome Row (Brand/Weather | Centered Nav Capsule | Clock & Control Center)
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }

        val leftBrandCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(12)
            }
        }
        brandBadgeView = TextView(this).apply {
            text = "Shibma TV"
            textSize = 15f
            maxLines = 1
        }
        weatherInlineView = TextView(this).apply {
            textSize = 11f
            visibility = View.GONE
        }
        leftBrandCol.addView(brandBadgeView)
        leftBrandCol.addView(weatherInlineView)
        headerRow.addView(leftBrandCol)

        val navCenterScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val navCenterWrap = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        navCapsule = GlassSegmentedNavBar(this).apply {
            setBackdropSource(backdropView)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }
        navCenterWrap.addView(navCapsule)
        navCenterScroll.addView(navCenterWrap)
        headerRow.addView(navCenterScroll)

        rightUtilsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(12)
            }
        }
        clockView = TextClock(this).apply {
            format12Hour = "h:mm a"
            format24Hour = "HH:mm"
            textSize = 18f
            setPadding(0, 0, dp(10), 0)
        }
        rightUtilsRow.addView(clockView)
        headerRow.addView(rightUtilsRow)
        contentLayer.addView(headerRow)

        // Scrollable Cinema Stage Body (strictly clipped inside viewport so scrolled rows never cover headerRow!)
        val bodyScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipChildren = true
            clipToPadding = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val bodyCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(0, dp(4), 0, dp(16))
        }

        // 2. Open Borderless Apple TV Top Shelf Showcase Stage (no glowing box frame around hero!)
        heroShowcaseStage = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val heroLeftCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(24)
            }
        }
        heroEyebrowView = TextView(this).apply {
            text = "★ TOP SHELF"
            textSize = 11.5f
            letterSpacing = 0.08f
            maxLines = 1
        }
        heroTitleView = TextView(this).apply {
            text = "Shibma Launcher"
            textSize = 29f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(8f, 0f, 2f, Color.argb(150, 0, 0, 0))
            setPadding(0, dp(2), 0, dp(2))
        }
        heroMetaView = TextView(this).apply {
            text = "Select any app below · Press OK to launch · Hold OK for folders & reorder"
            textSize = 12.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(6f, 0f, 1f, Color.argb(140, 0, 0, 0))
            setPadding(0, 0, 0, dp(12))
        }
        val heroCtaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        heroLaunchBtn = TvGlassUi.makeIconPill(this, "Launch", TvIconKind.LIVE_TV, tokens, lowRamPolicy.enabled, highlighted = true) {
            focusedHeroApp?.let { handleLaunchApp(it) } ?: launchLiveTv()
        }
        heroOptionsBtn = TvGlassUi.makeIconPill(this, "Options", TvIconKind.QUICK_SETTINGS, tokens, lowRamPolicy.enabled) {
            val target = focusedHeroApp ?: allDiscoveredApps.firstOrNull()
            if (target != null) showAppActionsDrawer(target) else openControlCenter()
        }
        heroAmbientBtn = TvGlassUi.makeIconPill(this, "Aerial", TvIconKind.SCREENSAVER, tokens, lowRamPolicy.enabled) {
            TvTransitions.startActivitySmooth(this, Intent(this, ScreensaverActivity::class.java))
        }
        heroCtaRow.addView(heroLaunchBtn)
        heroCtaRow.addView(heroOptionsBtn)
        heroCtaRow.addView(heroAmbientBtn)

        heroLeftCol.addView(heroEyebrowView)
        heroLeftCol.addView(heroTitleView)
        heroLeftCol.addView(heroMetaView)
        heroLeftCol.addView(heroCtaRow)
        heroShowcaseStage.addView(heroLeftCol)

        heroPreviewCard = LiquidGlassCardView(this).apply {
            setCornerRadiusDp(22f)
            setAlwaysHighlightGlass(false)
            elevation = dp(14).toFloat()
            layoutParams = LinearLayout.LayoutParams(dp(224), dp(126))
        }
        val previewFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        heroPreviewMeshBg = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        heroPreviewBanner = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            visibility = View.GONE
        }
        heroPreviewIcon = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER)
        }
        previewFrame.addView(heroPreviewMeshBg)
        previewFrame.addView(heroPreviewBanner)
        previewFrame.addView(heroPreviewIcon)
        heroPreviewCard.addView(previewFrame)
        heroShowcaseStage.addView(heroPreviewCard)

        bodyCol.addView(heroShowcaseStage)

        // 3. Category Pills + Folder / Sort Bar
        val catScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        categoryBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
        }
        catScroll.addView(categoryBar)
        bodyCol.addView(catScroll)

        // 4. Shelves & Widescreen Grid (unclipped children so scale + halo stay uncropped)
        val iconCache = LowRamMonitor.getOrCreateIconCache(lowRamPolicy.iconCacheSizeKb)
        val bannerCache = LowRamMonitor.getOrCreateBannerCache(lowRamPolicy.iconCacheSizeKb)
        val iconSz = prefs.getIconSizeMode()
        val locked = prefs.getLockedPackages()
        val pinned = prefs.getPinnedPackages()

        dockHeaderView = TextView(this).apply {
            text = "★ Top Shelf · Pinned Favourites"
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
            pinnedPackages = pinned,
            maxIconPx = lowRamPolicy.maxIconPx,
            iconCache = iconCache,
            bannerCache = bannerCache,
            onAppClick = { handleLaunchApp(it) },
            onAppLongClick = { showAppActionsDrawer(it) },
            onAppFocusedWithVisual = { app, banner, icon, brand -> updateHeroSpotlight(app, banner, icon, brand) }
        )
        dockRecycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@HomeActivity, RecyclerView.HORIZONTAL, false)
            adapter = dockAdapter
            isNestedScrollingEnabled = false
            clipChildren = false
            clipToPadding = false
            setItemViewCacheSize(lowRamPolicy.recyclerItemCacheSize)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        bodyCol.addView(dockRecycler)

        recentHeaderView = TextView(this).apply {
            text = "Continue · Recently Opened"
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
            pinnedPackages = pinned,
            maxIconPx = lowRamPolicy.maxIconPx,
            iconCache = iconCache,
            bannerCache = bannerCache,
            onAppClick = { handleLaunchApp(it) },
            onAppLongClick = { showAppActionsDrawer(it) },
            onAppFocusedWithVisual = { app, banner, icon, brand -> updateHeroSpotlight(app, banner, icon, brand) }
        )
        recentRecycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@HomeActivity, RecyclerView.HORIZONTAL, false)
            adapter = recentAdapter
            isNestedScrollingEnabled = false
            clipChildren = false
            clipToPadding = false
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
            pinnedPackages = pinned,
            maxIconPx = lowRamPolicy.maxIconPx,
            iconCache = iconCache,
            bannerCache = bannerCache,
            onAppClick = { handleLaunchApp(it) },
            onAppLongClick = { showAppActionsDrawer(it) },
            onAppFocusedWithVisual = { app, banner, icon, brand -> updateHeroSpotlight(app, banner, icon, brand) }
        )
        appGridRecycler = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@HomeActivity, prefs.getGridColumns())
            adapter = gridAdapter
            isNestedScrollingEnabled = false
            clipChildren = false
            clipToPadding = false
            setItemViewCacheSize(lowRamPolicy.recyclerItemCacheSize)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        bodyCol.addView(appGridRecycler)

        bodyScroll.addView(bodyCol)
        contentLayer.addView(bodyScroll)
        rootFrame.addView(contentLayer)

        drawerHost = GlassSideDrawerHost(rootFrame, contentLayer)
        focusOverlay = TvGlassUi.attachFocusOverlay(rootFrame, tokens, prefs.isFocusGlideEnabled())

        airMouseOverlay = AirMouseOverlayView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        rootFrame.addView(airMouseOverlay)
        setContentView(rootFrame)
    }

    private fun applyCurrentConfigurationToUi() {
        backdropView.applyTheme(tokens, wallpaper = decodedWallpaper, lowRamMode = lowRamPolicy.enabled)
        focusOverlay.applyTheme(tokens, enableGlide = prefs.isFocusGlideEnabled())
        heroPreviewCard.applyTheme(tokens, lowRamPolicy.enabled)
        heroLaunchBtn.applyTheme(tokens, lowRamPolicy.enabled)
        heroOptionsBtn.applyTheme(tokens, lowRamPolicy.enabled)
        heroAmbientBtn.applyTheme(tokens, lowRamPolicy.enabled)
        navCapsule.post { navCapsule.refreshFrosted() }

        val boldFont = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
        brandBadgeView.typeface = boldFont
        brandBadgeView.setTextColor(tokens.primaryTextColor)

        clockView.visibility = if (prefs.showClockSection()) View.VISIBLE else View.GONE
        clockView.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        clockView.setTextColor(tokens.primaryTextColor)

        weatherInlineView.setTextColor(tokens.accentColor)
        if (prefs.showWeatherSection()) {
            weatherInlineView.visibility = View.VISIBLE
            weatherInlineView.text = prefs.getCachedWeatherSummary().ifBlank { "Weather loading…" }
            if (!lowRamPolicy.enabled) {
                WeatherRepository.fetchWeatherAsync(prefs.getWeatherCity()) { summary ->
                    if (!summary.isNullOrBlank()) {
                        prefs.setCachedWeatherSummary(summary)
                        runOnUiThread { weatherInlineView.text = summary }
                    }
                }
            }
        } else {
            weatherInlineView.visibility = View.GONE
        }

        heroEyebrowView.setTextColor(tokens.accentColor)
        heroEyebrowView.typeface = boldFont
        heroTitleView.typeface = Typeface.create("sans-serif-light", Typeface.BOLD)
        heroTitleView.setTextColor(tokens.primaryTextColor)
        heroMetaView.setTextColor(tokens.secondaryTextColor)

        dockHeaderView.typeface = boldFont
        dockHeaderView.setTextColor(tokens.primaryTextColor)
        recentHeaderView.typeface = boldFont
        recentHeaderView.setTextColor(tokens.primaryTextColor)
        gridHeaderView.typeface = boldFont
        gridHeaderView.setTextColor(tokens.primaryTextColor)

        rebuildNavigationAndActions()

        val cols = prefs.getGridColumns()
        val gm = appGridRecycler.layoutManager as? GridLayoutManager
        if (gm != null && gm.spanCount != cols) gm.spanCount = cols

        val iconSz = prefs.getIconSizeMode()
        val locked = prefs.getLockedPackages()
        val pinned = prefs.getPinnedPackages()
        dockAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, iconSz, locked, pinned)
        recentAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, iconSz, locked, pinned)
        gridAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, iconSz, locked, pinned)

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

    private fun rebuildNavigationAndActions() {
        val activeIdx = navTabs.indexOfFirst { it.id == selectedNavSection }.coerceAtLeast(0)
        navCapsule.setTabs(navTabs, activeIdx, tokens) { _, item ->
            when (item.id) {
                "HOME" -> {
                    selectedNavSection = "HOME"
                    updateLayoutModeVisibility()
                }
                "APPS" -> {
                    selectedNavSection = "APPS"
                    updateLayoutModeVisibility()
                }
                "LIVE_TV" -> {
                    navCapsule.setActiveIndex(activeIdx, navTabs)
                    launchLiveTv()
                }
                "STORE" -> {
                    navCapsule.setActiveIndex(activeIdx, navTabs)
                    TvTransitions.startActivitySmooth(this, Intent(this, ShibmaStoreActivity::class.java))
                }
                "STUDIO" -> {
                    navCapsule.setActiveIndex(activeIdx, navTabs)
                    launchWithPinIfNeeded {
                        TvTransitions.startActivitySmooth(this, Intent(this, ThemeStudioActivity::class.java))
                    }
                }
                "TOOLS" -> {
                    navCapsule.setActiveIndex(activeIdx, navTabs)
                    showToolsQuickDrawer()
                }
            }
        }

        // Preserve TextClock + Search + Control Center
        rightUtilsRow.removeAllViews()
        rightUtilsRow.addView(clockView)
        rightUtilsRow.addView(TvGlassUi.makeIconPill(this, "", TvIconKind.SEARCH, tokens, lowRamPolicy.enabled) {
            showSearchOverlay()
        })
        val sleepLeft = prefs.getSleepTimerRemainingMinutes()
        val ctrlLabel = if (sleepLeft > 0) "${sleepLeft}m" else "Controls"
        rightUtilsRow.addView(
            TvGlassUi.makeIconPill(
                context = this,
                label = ctrlLabel,
                iconKind = TvIconKind.CONTROL_CENTER,
                tokens = tokens,
                lowRam = lowRamPolicy.enabled,
                highlighted = sleepLeft > 0
            ) {
                openControlCenter()
            }
        )
    }

    private fun updateLayoutModeVisibility() {
        val layout = prefs.getLayoutMode()
        val forceAppsView = selectedNavSection == "APPS"
        val showHero = !forceAppsView &&
            prefs.isHeroShowcaseEnabled() &&
            layout != HomeLayoutMode.MINIMAL_GRID &&
            layout != HomeLayoutMode.FULL_DRAWER

        heroShowcaseStage.visibility = if (showHero) View.VISIBLE else View.GONE

        val showDock = !forceAppsView && prefs.showDockSection() && layout != HomeLayoutMode.MINIMAL_GRID && layout != HomeLayoutMode.FULL_DRAWER
        val showRecent = !forceAppsView && prefs.showRecentRow() && (layout == HomeLayoutMode.MODULAR || layout == HomeLayoutMode.CONTENT_DASHBOARD)
        val showGrid = forceAppsView || layout != HomeLayoutMode.HORIZONTAL_DOCK

        dockHeaderView.visibility = if (showDock && (dockAdapter?.itemCount ?: 0) > 0) View.VISIBLE else View.GONE
        dockRecycler.visibility = dockHeaderView.visibility
        recentHeaderView.visibility = if (showRecent && (recentAdapter?.itemCount ?: 0) > 0) View.VISIBLE else View.GONE
        recentRecycler.visibility = recentHeaderView.visibility
        gridHeaderView.visibility = if (showGrid) View.VISIBLE else View.GONE
        appGridRecycler.visibility = if (showGrid) View.VISIBLE else View.GONE
    }

    private fun updateHeroSpotlight(entry: AppEntry, banner: Bitmap?, icon: Bitmap?, brandColor: Int) {
        focusedHeroApp = entry
        backdropView.setReactiveFocusAccent(brandColor, lowRamPolicy.enabled)
        heroPreviewCard.setBrandTintColor(brandColor)

        val isPinned = entry.packageName in prefs.getPinnedPackages()
        val eyebrow = when {
            isPinned -> "★ PINNED TOP SHELF"
            entry.isTvLeanback -> "ANDROID TV SHOWCASE"
            else -> "SHIBMA SPOTLIGHT"
        }
        heroEyebrowView.text = eyebrow
        heroTitleView.text = entry.label
        val sizeStr = if (entry.apkSizeMb > 0.1f) String.format(" · %.1f MB", entry.apkSizeMb) else ""
        heroMetaView.text = "${entry.packageName} · v${entry.versionName.ifBlank { "?" }}$sizeStr · Hold OK to organize"

        if (banner != null) {
            heroPreviewBanner.setImageBitmap(banner)
            heroPreviewBanner.visibility = View.VISIBLE
            heroPreviewMeshBg.visibility = View.GONE
            heroPreviewIcon.visibility = View.GONE
        } else {
            heroPreviewBanner.visibility = View.GONE
            heroPreviewMeshBg.visibility = View.VISIBLE
            heroPreviewIcon.visibility = View.VISIBLE
            heroPreviewIcon.setImageBitmap(icon)
            val grad = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    ColorUtils.blendARGB(brandColor, 0xFF1A2236.toInt(), 0.35f),
                    ColorUtils.blendARGB(brandColor, 0xFF070B14.toInt(), 0.72f)
                )
            )
            heroPreviewMeshBg.background = grad
        }

        if (!tokens.reduceMotion && tokens.animationSpeed > 0f) {
            heroTitleView.alpha = 0.55f
            heroPreviewCard.alpha = 0.70f
            heroTitleView.animate().alpha(1f).setDuration(175L).start()
            heroPreviewCard.animate().alpha(1f).setDuration(175L).start()
        }
    }

    private fun rebuildCategoryChips() {
        categoryBar.removeAllViews()
        val customCats = prefs.getCustomCategories().keys.toList()
        val tabs = listOf("ALL", "TOP SHELF", "RECENT") + customCats
        tabs.forEach { tab ->
            val selected = selectedCategoryFilter == tab
            categoryBar.addView(
                TvGlassUi.makeIconPill(
                    context = this,
                    label = tab,
                    iconKind = when (tab) {
                        "TOP SHELF" -> TvIconKind.STAR
                        "RECENT" -> TvIconKind.TIMER
                        else -> if (tab in customCats) TvIconKind.FOLDER else null
                    },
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
        categoryBar.addView(
            TvGlassUi.makeIconPill(this, "+ Folder", TvIconKind.PLUS, tokens, lowRamPolicy.enabled) {
                drawerHost.showTextPrompt(
                    title = "Create App Folder",
                    message = "Create a custom tab for grouping apps on Home",
                    initialText = "",
                    hint = "e.g., Streaming, Sports, Kids",
                    tokens = tokens,
                    lowRam = lowRamPolicy.enabled,
                    positiveLabel = "Create"
                ) { raw ->
                    val name = raw.trim()
                    if (name.isNotBlank()) {
                        val map = prefs.getCustomCategories().toMutableMap()
                        if (!map.containsKey(name)) map[name] = emptySet()
                        prefs.saveCustomCategories(map)
                        selectedCategoryFilter = name
                        rebuildCategoryChips()
                        filterAndDisplayApps()
                    }
                }
            }
        )
        categoryBar.addView(
            TvGlassUi.makeIconPill(this, "Sort: ${prefs.getSortOrder().displayName}", TvIconKind.SORT, tokens, lowRamPolicy.enabled) {
                showSortDrawer()
            }
        )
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
                if (focusedHeroApp == null && discovered.isNotEmpty()) {
                    val first = discovered.first()
                    val banner = LowRamMonitor.getOrCreateBannerCache(lowRamPolicy.iconCacheSizeKb).get(first.packageName)
                    val icon = LowRamMonitor.getOrCreateIconCache(lowRamPolicy.iconCacheSizeKb).get(first.packageName)
                    val brand = LowRamMonitor.getCachedBrandColor(first.packageName) ?: tokens.accentColor
                    updateHeroSpotlight(first, banner, icon, brand)
                }
            }
        }
    }

    private fun filterAndDisplayApps() {
        val orderedPinned = prefs.getOrderedPinnedPackages()
        val pinnedSet = prefs.getPinnedPackages()
        val recentOrder = prefs.getRecentPackages()
        val customCats = prefs.getCustomCategories()

        val dockList = orderedPinned.mapNotNull { pkg -> allDiscoveredApps.firstOrNull { it.packageName == pkg } }
        dockAdapter?.submitList(dockList)

        val recentList = recentOrder.mapNotNull { pkg -> allDiscoveredApps.firstOrNull { it.packageName == pkg } }
        recentAdapter?.submitList(recentList)

        val catFiltered = when (selectedCategoryFilter) {
            "ALL" -> allDiscoveredApps
            "TOP SHELF" -> dockList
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

        dockAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, prefs.getIconSizeMode(), prefs.getLockedPackages(), pinnedSet)
        recentAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, prefs.getIconSizeMode(), prefs.getLockedPackages(), pinnedSet)
        gridAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, prefs.getIconSizeMode(), prefs.getLockedPackages(), pinnedSet)
        gridAdapter?.submitList(sorted)

        val searchNote = if (searchFilter.isNotBlank()) " · Filter: \"$searchFilter\"" else ""
        gridHeaderView.text = "Applications (${sorted.size})$searchNote"
        updateLayoutModeVisibility()
    }

    private fun openControlCenter() {
        TvControlCenter.show(
            activity = this,
            drawerHost = drawerHost,
            prefs = prefs,
            tokens = tokens,
            lowRam = lowRamPolicy.enabled,
            onLaunchLiveTv = { launchLiveTv() },
            onWithPin = { action -> launchWithPinIfNeeded(action) },
            onPreferencesChanged = {
                loadResolvedThemeAndPolicy()
                applyCurrentConfigurationToUi()
                scheduleSleepTimerTick()
            }
        )
    }

    private fun showToolsQuickDrawer() {
        drawerHost.showDrawer(
            title = "Shibma Utilities",
            subtitle = "System tools, storage & companion remote setup",
            tokens = tokens,
            lowRam = lowRamPolicy.enabled,
            items = listOf(
                DrawerActionItem("Application Manager", "Versions, APK size, hide/restore & uninstall", TvIconKind.APPS_GRID) {
                    launchWithPinIfNeeded { TvTransitions.startActivitySmooth(this, Intent(this, AppManagerActivity::class.java)) }
                },
                DrawerActionItem("Device Centre", "Hardware RAM, USB storage, IP & telemetry", TvIconKind.DEVICE) {
                    TvTransitions.startActivitySmooth(this, Intent(this, DeviceCentreActivity::class.java))
                },
                DrawerActionItem("Built-in File Manager", "Internal & USB storage, wallpapers & APKs", TvIconKind.FILE_MANAGER) {
                    TvTransitions.startActivitySmooth(this, Intent(this, FileManagerActivity::class.java))
                },
                DrawerActionItem("Phone Companion (QR)", "Transfer APKs & wallpapers from your phone", TvIconKind.PHONE_QR) {
                    TvTransitions.startActivitySmooth(this, Intent(this, PhoneCompanionActivity::class.java))
                },
                DrawerActionItem("Remote & Air Mouse", "Prism/Dot cursor & CARO UDP remote bridge", TvIconKind.REMOTE) {
                    TvTransitions.startActivitySmooth(this, Intent(this, InputSettingsActivity::class.java))
                },
                DrawerActionItem("Aerial Ambient Mode", "Start Apple TV-style horizon screensaver", TvIconKind.SCREENSAVER) {
                    TvTransitions.startActivitySmooth(this, Intent(this, ScreensaverActivity::class.java))
                }
            )
        )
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

    private fun scheduleSleepTimerTick() {
        idleHandler.removeCallbacks(sleepTimerRunnable)
        if (prefs.getSleepTimerRemainingMinutes() > 0) {
            idleHandler.postDelayed(sleepTimerRunnable, 15_000L)
        }
    }

    private fun launchLiveTv() {
        val intent = appRepo.findLiveTvIntent()
        if (intent != null) {
            runCatching { startActivity(intent) }.onFailure {
                Toast.makeText(this, "Unable to open Live TV activity", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "No vendor Live TV package found; use Stock Launcher from Controls", Toast.LENGTH_LONG).show()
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
                    rebuildCategoryChips()
                    filterAndDisplayApps()
                }
            }
        )
    }

    private fun showAppActionsDrawer(entry: AppEntry) {
        val isPinned = prefs.getPinnedPackages().contains(entry.packageName)
        val isLocked = prefs.getLockedPackages().contains(entry.packageName)

        val list = arrayListOf(
            DrawerActionItem(
                title = if (isPinned) "Unpin from Top Shelf" else "Pin to Top Shelf",
                subtitle = "Feature prominently below Spotlight",
                icon = TvIconKind.STAR,
                selected = isPinned
            ) {
                prefs.togglePinnedPackage(entry.packageName)
                filterAndDisplayApps()
            }
        )
        if (isPinned) {
            list.add(
                DrawerActionItem("Move Left on Top Shelf", "Shift position earlier on Home dock", TvIconKind.MOVE_LEFT) {
                    prefs.movePinnedPackage(entry.packageName, -1)
                    filterAndDisplayApps()
                }
            )
            list.add(
                DrawerActionItem("Move Right on Top Shelf", "Shift position later on Home dock", TvIconKind.MOVE_RIGHT) {
                    prefs.movePinnedPackage(entry.packageName, +1)
                    filterAndDisplayApps()
                }
            )
        }
        list.addAll(
            listOf(
                DrawerActionItem("Add to Folder / Category", "Group into custom Home tabs", TvIconKind.FOLDER) {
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
                    TvTransitions.startActivitySmooth(this, Intent(this, AppManagerActivity::class.java))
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
            title = "Add to Folder",
            message = "Enter folder tab name for ${entry.label}",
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
