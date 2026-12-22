package com.shibma.launcher.feature.home

import android.bluetooth.BluetoothAdapter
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
import android.speech.RecognizerIntent
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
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
import com.shibma.launcher.core.design.RealGlassBackdropEngine
import com.shibma.launcher.core.design.ShaderBackdropView
import com.shibma.launcher.core.design.ShaderTheme
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvFocusGlideOverlay
import com.shibma.launcher.core.design.TvGlassUi
import com.shibma.launcher.core.design.TvHoverHitTester
import com.shibma.launcher.core.design.TvIconKind
import com.shibma.launcher.core.design.TvTransitions
import com.shibma.launcher.core.design.TvVectorDrawable
import com.shibma.launcher.core.design.WallpaperDecoder
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.AppDiscoveryRepository
import com.shibma.launcher.core.system.AppEntry
import com.shibma.launcher.core.system.AppSortOrder
import com.shibma.launcher.core.system.CrashRecoveryGuard
import com.shibma.launcher.core.system.DayNightSchedule
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.HomeLayoutMode
import com.shibma.launcher.core.system.LauncherUpdateFlow
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.LowRamPolicy
import com.shibma.launcher.core.system.ShibmaPrefs
import com.shibma.launcher.core.system.StockLauncherGuard
import com.shibma.launcher.core.system.WeatherRepository
import java.util.Calendar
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
    private lateinit var contentLayer: FrameLayout
    private lateinit var headerScrimView: View
    private lateinit var backdropView: LiquidGlassBackdropView
    private lateinit var shaderBackdropView: ShaderBackdropView
    private lateinit var watchNextHeaderView: TextView
    private lateinit var watchNextScroll: HorizontalScrollView
    private lateinit var watchNextRow: LinearLayout
    private var safeModeActive = false
    private var healthyMarked = false
    private var bodyScrollListener: ViewTreeObserver.OnScrollChangedListener? = null
    private lateinit var drawerHost: GlassSideDrawerHost
    private lateinit var focusOverlay: TvFocusGlideOverlay

    private lateinit var brandBadgeView: TextView
    private lateinit var weatherInlineView: TextView
    private lateinit var headerRow: LinearLayout
    private lateinit var navCenterScroll: HorizontalScrollView
    private lateinit var headerSpacerView: View
    private lateinit var navCapsule: GlassSegmentedNavBar
    private lateinit var clockView: TextClock
    private lateinit var rightUtilsRow: LinearLayout
    private lateinit var catScroll: HorizontalScrollView
    private lateinit var bodyCol: LinearLayout
    private lateinit var glassOsDateView: TextClock
    private lateinit var glassOsStatusPill: LiquidGlassCardView
    private lateinit var glassOsStatusRow: LinearLayout
    private lateinit var glassOsRail: LiquidGlassCardView
    private lateinit var glassOsRailCol: LinearLayout
    private lateinit var glassOsNowPlayingCard: LiquidGlassCardView
    private lateinit var glassOsNpKicker: TextView
    private lateinit var glassOsNpTitle: TextView
    private lateinit var glassOsNpSub: TextView
    private lateinit var glassOsNpArtIcon: ImageView
    private lateinit var glassOsDockShell: LiquidGlassCardView

    private lateinit var heroShowcaseStage: LinearLayout
    private lateinit var heroTitleView: TextView
    private lateinit var heroMetaView: TextView
    private lateinit var heroCtaRow: LinearLayout
    private lateinit var bodyScroll: ScrollView
    private var focusedHeroApp: AppEntry? = null

    private lateinit var categoryBar: LinearLayout
    private lateinit var dockHeaderView: TextView
    private lateinit var dockRecycler: RecyclerView
    private lateinit var recentHeaderView: TextView
    private lateinit var recentRecycler: RecyclerView
    private lateinit var gridHeaderView: TextView
    private lateinit var appGridRecycler: RecyclerView
    private lateinit var airMouseOverlay: AirMouseOverlayView
    private lateinit var dragBannerCard: LiquidGlassCardView
    private lateinit var dragBannerLabel: TextView
    private lateinit var dragGhostCard: LiquidGlassCardView
    private lateinit var dragGhostLabel: TextView

    private var hoveredView: View? = null
    private var lastHoverRawX = -100f
    private var lastHoverRawY = -100f
    private var lastHoverDispatchMs = 0L
    private var dpadGrabApp: AppEntry? = null
    private var pendingPointerDownApp: AppEntry? = null
    private var pointerDownX = 0f
    private var pointerDownY = 0f
    private var pointerTotalTravel = 0f
    private var activePointerDragApp: AppEntry? = null
    private var udpDragHeld = false
    private var holdToGrabRunnable: Runnable? = null
    private var pendingBridgeTouchDownTime = 0L

    private var dockAdapter: AppTileAdapter? = null
    private var recentAdapter: AppTileAdapter? = null
    private var gridAdapter: AppTileAdapter? = null

    private var allDiscoveredApps: List<AppEntry> = emptyList()
    private var selectedNavSection: String = "HOME"
    private var selectedCategoryFilter: String = "ALL"
    private var searchFilter: String = ""
    private var decodedWallpaper: Bitmap? = null
    private var cachedWallpaperKey: String = ""
    private var cachedDominantColor: Int? = null
    private var sharedGlassBackdropBmp: Bitmap? = null
    private var sharedGlassBackdropKey: String = ""
    private var isChromeIdleFaded = false

    private val navTabs = listOf(
        NavTabItem("HOME", "Home", TvIconKind.HOME),
        NavTabItem("APPS", "Apps", TvIconKind.APPS_GRID),
        NavTabItem("LIVE_TV", "Live TV", TvIconKind.LIVE_TV),
        NavTabItem("STUDIO", "Studio", TvIconKind.STUDIO),
        NavTabItem("TOOLS", "Tools", TvIconKind.DEVICE)
    )

    private var caroBridgeServer: CaroBridgeServer? = null
    private val idleHandler = Handler(Looper.getMainLooper())
    private val idleFadeRunnable = Runnable {
        if (!isFinishing && prefs.isIdleChromeFadeEnabled() && !drawerHost.isOpen() && !GlassOsControlCenter.isOpen(rootFrame)) {
            isChromeIdleFaded = true
            bodyScroll.animate().alpha(0.18f).setDuration(600L).start()
            headerRow.animate().alpha(0.28f).setDuration(600L).start()
            glassOsRail.animate().alpha(0.20f).setDuration(600L).start()
        }
    }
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

    private val voiceSearchLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val matches = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = matches?.firstOrNull()?.trim().orEmpty()
        if (spoken.isNotBlank()) {
            searchFilter = spoken
            filterAndDisplayApps()
            Toast.makeText(this, "Filtered: \"$spoken\"", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = ShibmaPrefs(this)
        appRepo = AppDiscoveryRepository(this)
        safeModeActive = CrashRecoveryGuard.recordLaunchStart(this)
        loadResolvedThemeAndPolicy()
        buildUi()
        applyCurrentConfigurationToUi()
        reloadApps()
        LauncherUpdateFlow.checkAndPrompt(this, manual = false)

        if (safeModeActive) {
            Toast.makeText(this, "Safe Mode active after repeated restarts (shaders paused)", Toast.LENGTH_LONG).show()
        } else if (!prefs.isFirstRunCompleted() && !prefs.hasAnySavedCustomization()) {
            rootFrame.post { showFirstRunSetupWizard() }
        } else if (!prefs.isFirstRunCompleted()) {
            prefs.setFirstRunCompleted(true)
        }
    }

    override fun onResume() {
        super.onResume()
        if (prefs.isAutoCleanRamOnHomeEnabled()) {
            LowRamMonitor.trimCachesSilently()
        }
        loadResolvedThemeAndPolicy()
        applyCurrentConfigurationToUi()
        reloadApps()
        if (::shaderBackdropView.isInitialized) shaderBackdropView.onResume()
        startOrStopCaroBridge()
        resetScreensaverTimer()
        scheduleSleepTimerTick()
    }

    override fun onPause() {
        if (!healthyMarked) {
            CrashRecoveryGuard.markHealthySession(this)
            healthyMarked = true
        }
        if (::shaderBackdropView.isInitialized) shaderBackdropView.onPause()
        idleHandler.removeCallbacks(screensaverRunnable)
        idleHandler.removeCallbacks(idleFadeRunnable)
        idleHandler.removeCallbacks(sleepTimerRunnable)
        holdToGrabRunnable?.let { idleHandler.removeCallbacks(it) }
        holdToGrabRunnable = null
        endActiveDragVisuals()
        ShibmaAirMouseAccessibilityService.foregroundHandler = null
        caroBridgeServer?.close()
        caroBridgeServer = null
        super.onPause()
    }

    override fun onDestroy() {
        bodyScrollListener?.let { listener ->
            if (::bodyScroll.isInitialized && bodyScroll.viewTreeObserver.isAlive) {
                bodyScroll.viewTreeObserver.removeOnScrollChangedListener(listener)
            }
        }
        bodyScrollListener = null
        dockAdapter?.shutdown()
        recentAdapter?.shutdown()
        gridAdapter?.shutdown()
        dockAdapter?.clearDrawableCaches()
        recentAdapter?.clearDrawableCaches()
        gridAdapter?.clearDrawableCaches()
        sharedGlassBackdropBmp?.recycle()
        sharedGlassBackdropBmp = null
        idleHandler.removeCallbacks(idleFadeRunnable)
        holdToGrabRunnable?.let { idleHandler.removeCallbacks(it) }
        ShibmaAirMouseAccessibilityService.foregroundHandler = null
        caroBridgeServer?.close()
        super.onDestroy()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        resetScreensaverTimer()
        val grabbed = dpadGrabApp
        if (grabbed != null && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    handleDpadGrabStep(grabbed, event.keyCode)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    finishDpadGrab(grabbed)
                    return true
                }
            }
        }
        if (event.action == KeyEvent.ACTION_UP) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (grabbed != null) {
                    finishDpadGrab(grabbed)
                    return true
                }
                when {
                    GlassOsControlCenter.isOpen(rootFrame) -> {
                        GlassOsControlCenter.dismiss(rootFrame)
                        return true
                    }
                    drawerHost.isOpen() -> {
                        drawerHost.dismiss()
                        return true
                    }
                    searchFilter.isNotBlank() -> {
                        searchFilter = ""
                        filterAndDisplayApps()
                        return true
                    }
                    selectedCategoryFilter != "ALL" -> {
                        selectedCategoryFilter = "ALL"
                        rebuildCategoryChips()
                        filterAndDisplayApps()
                        return true
                    }
                    selectedNavSection != "HOME" -> {
                        selectedNavSection = "HOME"
                        navCapsule.setActiveIndex(0, navTabs)
                        updateLayoutModeVisibility()
                        return true
                    }
                    ::bodyScroll.isInitialized && bodyScroll.scrollY > 24 -> {
                        bodyScroll.smoothScrollTo(0, 0)
                        navCapsule.requestFocus()
                        return true
                    }
                }
                return true
            }
            if (event.keyCode == KeyEvent.KEYCODE_MENU) {
                when {
                    GlassOsControlCenter.isOpen(rootFrame) -> GlassOsControlCenter.dismiss(rootFrame)
                    drawerHost.isOpen() -> drawerHost.dismiss()
                    else -> openControlCenter()
                }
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
        val hoverTargetRoot = (rootFrame.findViewWithTag<View>("glass_os_control_center_overlay") as? ViewGroup)
            ?: (drawerHost.getActiveOverlay() as? ViewGroup)
            ?: contentLayer
        when (ev.actionMasked) {
            MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_HOVER_ENTER -> {
                val now = SystemClock.uptimeMillis()
                if (ev.actionMasked == MotionEvent.ACTION_HOVER_ENTER ||
                    (now - lastHoverDispatchMs >= 16L &&
                        (kotlin.math.abs(ev.rawX - lastHoverRawX) >= 3f || kotlin.math.abs(ev.rawY - lastHoverRawY) >= 3f))
                ) {
                    lastHoverDispatchMs = now
                    lastHoverRawX = ev.rawX
                    lastHoverRawY = ev.rawY
                    hoveredView = TvHoverHitTester.updateHoverAtWindowPos(hoverTargetRoot, ev.rawX, ev.rawY, focusOverlay, hoveredView)
                }
            }
            MotionEvent.ACTION_HOVER_EXIT -> {
                lastHoverDispatchMs = 0L
                TvHoverHitTester.clearHover(focusOverlay, hoveredView)
                hoveredView = null
            }
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        resetScreensaverTimer()
        if (drawerHost.isOpen()) {
            return super.dispatchTouchEvent(ev)
        }
        val density = resources.displayMetrics.density
        val slopPx = 14f * density

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val hit = findAppTileAtWindowPos(ev.rawX, ev.rawY)
                pendingPointerDownApp = hit?.second
                pointerDownX = ev.rawX
                pointerDownY = ev.rawY
                pointerTotalTravel = 0f
                holdToGrabRunnable?.let { idleHandler.removeCallbacks(it) }
                if (hit != null) {
                    val app = hit.second
                    val r = Runnable {
                        if (pendingPointerDownApp?.packageName == app.packageName && activePointerDragApp == null) {
                            beginPointerDrag(app, ev.rawX, ev.rawY)
                            val cancel = MotionEvent.obtain(ev.downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, ev.x, ev.y, 0)
                            super.dispatchTouchEvent(cancel)
                            cancel.recycle()
                        }
                    }
                    holdToGrabRunnable = r
                    idleHandler.postDelayed(r, 340L)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - pointerDownX
                val dy = ev.rawY - pointerDownY
                pointerTotalTravel = kotlin.math.hypot(dx, dy)
                if (pointerTotalTravel > slopPx && activePointerDragApp == null) {
                    holdToGrabRunnable?.let { idleHandler.removeCallbacks(it) }
                    pendingPointerDownApp = null
                }
                val dragging = activePointerDragApp
                if (dragging != null) {
                    updatePointerDrag(dragging, ev.rawX, ev.rawY)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                holdToGrabRunnable?.let { idleHandler.removeCallbacks(it) }
                holdToGrabRunnable = null
                val dragging = activePointerDragApp
                if (dragging != null) {
                    finishPointerDrag(dragging, ev.rawX, ev.rawY, canceled = ev.actionMasked == MotionEvent.ACTION_CANCEL)
                    pendingPointerDownApp = null
                    return true
                }
                pendingPointerDownApp = null
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun loadResolvedThemeAndPolicy() {
        val snap = LowRamMonitor.readSnapshot(this)
        val userLowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        val effectiveTier = if (safeModeActive || userLowRam) {
            com.shibma.launcher.core.system.HardwareTier.LITE
        } else {
            snap.hardwareTier
        }
        lowRamPolicy = LowRamMonitor.policyForTier(effectiveTier)

        var cfg = prefs.getThemeConfig()
        if (prefs.isDayNightScheduleEnabled()) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val night = DayNightSchedule.isNightHour(hour, prefs.getDayStartHour(), prefs.getNightStartHour())
            if (cfg.isDark != night) {
                cfg = cfg.copy(isDark = night)
            }
        }
        val activeProfile = prefs.getActiveProfile()
        if (activeProfile.accentOverride != null && cfg.customAccentColor == null) {
            cfg = cfg.copy(customAccentColor = activeProfile.accentOverride)
        }
        if (safeModeActive) {
            cfg = cfg.copy(shader = cfg.shader.copy(theme = ShaderTheme.OFF), reduceMotion = true)
        }
        // Always greet with a rich scenic photo instead of a flat/bland gradient when Glass OS Mode is on
        if (prefs.isGlassOsModeEnabled() &&
            !cfg.wallpaperStyle.isStockPhoto &&
            cfg.wallpaperStyle != WallpaperStyle.CUSTOM_IMAGE &&
            cfg.shader.theme == ShaderTheme.OFF
        ) {
            cfg = cfg.copy(wallpaperStyle = WallpaperStyle.PHOTO_ALPINE_LAKE, backgroundDimAlpha = cfg.backgroundDimAlpha.coerceAtMost(0.28f))
        }

        val reqW = if (lowRamPolicy.enabled) 960 else 1280
        val reqH = if (lowRamPolicy.enabled) 540 else 720
        val wpKey = "${cfg.wallpaperStyle.name}|${cfg.customWallpaperUri.orEmpty()}|${reqW}x$reqH"
        if (wpKey != cachedWallpaperKey) {
            cachedWallpaperKey = wpKey
            decodedWallpaper = WallpaperDecoder.decodeForTheme(
                context = this,
                config = cfg,
                reqWidth = reqW,
                reqHeight = reqH
            )
            cachedDominantColor = decodedWallpaper?.let { WallpaperDecoder.extractDominantColor(it) }
        }
        tokens = ThemeEngine.resolve(cfg, wallpaperDominantColor = cachedDominantColor, lowRamMode = lowRamPolicy.enabled)
    }

    private fun buildUi() {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        rootFrame = FrameLayout(this)
        backdropView = LiquidGlassBackdropView(this)
        rootFrame.addView(backdropView)
        shaderBackdropView = ShaderBackdropView(this).apply {
            onShaderUnavailable = {
                backdropView.visibility = View.VISIBLE
            }
        }
        rootFrame.addView(shaderBackdropView)

        contentLayer = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        // Scrollable Cinema Stage Body runs full-bleed beneath the top floating Liquid Glass bar
        bodyScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipChildren = true
            clipToPadding = true
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        bodyCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(24), dp(66), dp(24), dp(18))
        }

        // Subtle top fade scrim behind floating chrome that ramps in gently only while scrolled
        headerScrimView = View(this).apply {
            alpha = 0f
            isClickable = false
            isFocusable = false
            elevation = dp(12).toFloat()
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(145, 8, 10, 18), Color.TRANSPARENT)
            )
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(74), Gravity.TOP)
        }

        // 1. Floating Top Liquid Glass Chrome Row (Brand/Weather | Centered Nav Capsule | Clock & Control Center)
        headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            elevation = dp(18).toFloat()
            clipChildren = false
            clipToPadding = false
            setPadding(dp(24), dp(8), dp(24), dp(2))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP)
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
        glassOsDateView = TextClock(this).apply {
            format12Hour = "EEEE, d MMMM"
            format24Hour = "EEEE, d MMMM"
            textSize = 11.5f
            visibility = View.GONE
        }
        leftBrandCol.addView(brandBadgeView)
        leftBrandCol.addView(glassOsDateView)
        leftBrandCol.addView(weatherInlineView)
        headerRow.addView(leftBrandCol)

        navCenterScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipChildren = false
            clipToPadding = false
            setPadding(0, dp(6), 0, dp(6))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val navCenterWrap = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        navCapsule = GlassSegmentedNavBar(this).apply {
            setBackdropSources(listOf(backdropView, bodyScroll))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }
        navCenterWrap.addView(navCapsule)
        navCenterScroll.addView(navCenterWrap)
        headerRow.addView(navCenterScroll)

        headerSpacerView = View(this).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }
        headerRow.addView(headerSpacerView)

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

        glassOsStatusPill = LiquidGlassCardView(this).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(22f)
            setFocusScaleFactor(1.03f)
            visibility = View.GONE
            setPadding(dp(15), dp(8), dp(15), dp(8))
            setOnClickListener { openControlCenter() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(12) }
        }
        glassOsStatusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        glassOsStatusPill.addView(glassOsStatusRow)
        headerRow.addView(glassOsStatusPill)

        // 2. Minimal Apple TV Spotlight Strip (clean white title, concise meta, 1-tap Pin & Options)
        heroShowcaseStage = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
            setPadding(dp(6), dp(4), dp(6), dp(6))
        }
        val heroLeftCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(16)
            }
        }
        heroTitleView = TextView(this).apply {
            text = "Shibma Launcher"
            textSize = 23f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(2f, 0f, 1f, Color.argb(120, 0, 0, 0))
        }
        heroMetaView = TextView(this).apply {
            text = "Press OK to launch · Hold OK to add to Top Shelf or organize"
            textSize = 13f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, 0)
        }
        heroLeftCol.addView(heroTitleView)
        heroLeftCol.addView(heroMetaView)
        heroShowcaseStage.addView(heroLeftCol)

        heroCtaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        heroShowcaseStage.addView(heroCtaRow)
        bodyCol.addView(heroShowcaseStage)

        // Optional Glass OS Mode centered Now Playing / Spotlight banner
        glassOsNowPlayingCard = LiquidGlassCardView(this).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(22f)
            setFocusScaleFactor(1.02f)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = dp(64)
                rightMargin = dp(64)
                topMargin = dp(8)
                bottomMargin = dp(12)
            }
            setPadding(dp(16), dp(12), dp(18), dp(12))
            setOnClickListener {
                val np = ShibmaNowPlayingService.readCurrentMedia(this@HomeActivity)
                if (np != null && np.title.isNotBlank()) {
                    ShibmaNowPlayingService.togglePlayPause(this@HomeActivity)
                    refreshGlassOsNowPlayingCard()
                } else {
                    focusedHeroApp?.let { handleLaunchApp(it) }
                }
            }
        }
        val npCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val npRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        glassOsNpArtIcon = ImageView(this).apply {
            setImageDrawable(TvVectorDrawable(TvIconKind.MUSIC, Color.WHITE))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.argb(120, 47, 140, 255))
            }
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(14) }
        }
        val npTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        glassOsNpKicker = TextView(this).apply {
            text = "NOW PLAYING"
            textSize = 9.5f
            letterSpacing = 0.14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(0xB8E2E8F0.toInt())
        }
        glassOsNpTitle = TextView(this).apply {
            text = "Shibma Launcher"
            textSize = 18f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        glassOsNpSub = TextView(this).apply {
            text = "Focus an app to spotlight · OK to launch"
            textSize = 12f
            setTextColor(0xCCE2E8F0.toInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        npTextCol.addView(glassOsNpKicker)
        npTextCol.addView(glassOsNpTitle)
        npTextCol.addView(glassOsNpSub)
        npRow.addView(glassOsNpArtIcon)
        npRow.addView(npTextCol)
        npCol.addView(npRow)
        // Thin minimal frosted playback/spotlight bar
        npCol.addView(FrameLayout(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(2).toFloat()
                setColor(Color.argb(64, 255, 255, 255))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(3)
            ).apply { topMargin = dp(10) }
            addView(View(this@HomeActivity).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dp(2).toFloat()
                    setColor(Color.WHITE)
                }
                layoutParams = FrameLayout.LayoutParams(dp(180), ViewGroup.LayoutParams.MATCH_PARENT)
            })
        })
        glassOsNowPlayingCard.addView(npCol)
        bodyCol.addView(glassOsNowPlayingCard)

        // 3. Category Pills + Folder / Sort Bar
        catScroll = HorizontalScrollView(this).apply {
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
            text = "★ Top Shelf · Pinned"
            textSize = 15.5f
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
        glassOsDockShell = LiquidGlassCardView(this).apply {
            isFocusable = false
            isClickable = false
            setInteractiveGlass(false)
            setCornerRadiusDp(26f)
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
        dockRecycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@HomeActivity, RecyclerView.HORIZONTAL, false)
            adapter = dockAdapter
            isNestedScrollingEnabled = false
            clipChildren = false
            clipToPadding = false
            setItemViewCacheSize(lowRamPolicy.recyclerItemCacheSize)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        glassOsDockShell.addView(dockRecycler)
        bodyCol.addView(glassOsDockShell)

        recentHeaderView = TextView(this).apply {
            text = "Recently Used"
            textSize = 15.5f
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

        watchNextHeaderView = TextView(this).apply {
            text = "Continue Watching"
            textSize = 15.5f
            setPadding(dp(4), dp(2), 0, dp(4))
            visibility = View.GONE
        }
        bodyCol.addView(watchNextHeaderView)
        watchNextScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipChildren = false
            clipToPadding = false
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        watchNextRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        watchNextScroll.addView(watchNextRow)
        bodyCol.addView(watchNextScroll)

        gridHeaderView = TextView(this).apply {
            text = "All Applications"
            textSize = 15.5f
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
        contentLayer.addView(headerScrimView)
        contentLayer.addView(headerRow)

        // Optional Glass OS floating vertical left Optical Liquid Glass icon rail (concentric pill geometry)
        glassOsRail = LiquidGlassCardView(this).apply {
            isFocusable = false
            isClickable = false
            setInteractiveGlass(false)
            setCornerRadiusDp(28f)
            elevation = dp(20).toFloat()
            visibility = View.GONE
            setPadding(dp(10), dp(12), dp(10), dp(12))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.START or Gravity.CENTER_VERTICAL
            ).apply { marginStart = dp(14) }
        }
        glassOsRailCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        glassOsRail.addView(glassOsRailCol)
        contentLayer.addView(glassOsRail)

        rootFrame.addView(contentLayer)

        val listener = ViewTreeObserver.OnScrollChangedListener {
            if (isFinishing || !::bodyScroll.isInitialized || !::navCapsule.isInitialized) return@OnScrollChangedListener
            val sy = bodyScroll.scrollY.coerceAtLeast(0)
            if (::headerScrimView.isInitialized) {
                headerScrimView.alpha = (sy / dp(48).toFloat()).coerceIn(0f, 1f)
            }
            navCapsule.requestLiveRefresh(33L)
        }
        bodyScrollListener = listener
        bodyScroll.viewTreeObserver.addOnScrollChangedListener(listener)

        drawerHost = GlassSideDrawerHost(rootFrame, contentLayer)
        focusOverlay = TvGlassUi.attachFocusOverlay(rootFrame, tokens, prefs.isFocusGlideEnabled())

        dragBannerLabel = TextView(this).apply {
            text = "★ Drop here to Pin to Top Shelf"
            textSize = 14f
            maxLines = 1
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        dragBannerCard = LiquidGlassCardView(this).apply {
            isFocusable = false
            isClickable = false
            setCornerRadiusDp(22f)
            applyTheme(tokens, lowRamPolicy.enabled)
            setAlwaysHighlightGlass(true)
            setPadding(dp(20), dp(10), dp(20), dp(10))
            addView(dragBannerLabel)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                topMargin = dp(64)
            }
            visibility = View.GONE
        }
        rootFrame.addView(dragBannerCard)

        dragGhostLabel = TextView(this).apply {
            textSize = 14f
            maxLines = 1
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        dragGhostCard = LiquidGlassCardView(this).apply {
            isFocusable = false
            isClickable = false
            setCornerRadiusDp(18f)
            applyTheme(tokens, lowRamPolicy.enabled)
            setAlwaysHighlightGlass(true)
            setPadding(dp(18), dp(12), dp(18), dp(12))
            addView(dragGhostLabel)
            layoutParams = FrameLayout.LayoutParams(dp(180), dp(58))
            visibility = View.GONE
            elevation = dp(24).toFloat()
        }
        rootFrame.addView(dragGhostCard)

        airMouseOverlay = AirMouseOverlayView(this).apply {
            elevation = dp(80).toFloat()
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        rootFrame.addView(airMouseOverlay)
        setContentView(rootFrame)
    }

    private fun applyCurrentConfigurationToUi() {
        val overscanPx = (prefs.getOverscanMarginDp() * resources.displayMetrics.density).toInt()
        (contentLayer.layoutParams as? FrameLayout.LayoutParams)?.apply {
            setMargins(overscanPx, overscanPx, overscanPx, overscanPx)
            contentLayer.layoutParams = this
        }

        backdropView.applyTheme(tokens, wallpaper = decodedWallpaper, lowRamMode = lowRamPolicy.enabled)
        val useLiveShader = tokens.shader.theme != ShaderTheme.OFF && !tokens.reduceMotion && !safeModeActive
        shaderBackdropView.applyConfig(
            config = tokens.shader,
            tierDefaultScale = lowRamPolicy.shaderScale,
            tierDefaultFps = lowRamPolicy.shaderFpsCap,
            primaryAccent = tokens.accentColor,
            secondaryAccent = tokens.secondaryAccentColor,
            isDark = tokens.isDark,
            dimAlpha = tokens.backgroundDimAlpha,
            reduceMotion = tokens.reduceMotion || safeModeActive
        )
        backdropView.visibility = if (useLiveShader) View.GONE else View.VISIBLE

        focusOverlay.applyTheme(tokens, enableGlide = prefs.isFocusGlideEnabled())
        navCapsule.post { navCapsule.refreshFrosted() }

        val boldFont = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
        brandBadgeView.typeface = boldFont
        brandBadgeView.setTextColor(tokens.primaryTextColor)
        val activeProf = prefs.getActiveProfile()
        val profSuffix = if (activeProf.id != com.shibma.launcher.core.system.LauncherProfile.DEFAULT_ID) " · ${activeProf.name}" else ""
        brandBadgeView.text = if (prefs.isGreetingEnabled()) {
            val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val greet = when {
                h < 12 -> "Good Morning"
                h < 17 -> "Good Afternoon"
                else -> "Good Evening"
            }
            val name = prefs.getGreetingName()
            if (name.isNotBlank()) "$greet, $name$profSuffix" else "$greet$profSuffix"
        } else {
            "Shibma TV$profSuffix"
        }

        val clockMode = prefs.getClockFormatMode()
        clockView.format12Hour = if (clockMode == "24H") "HH:mm" else "h:mm a"
        clockView.format24Hour = if (clockMode == "12H") "h:mm a" else "HH:mm"
        clockView.visibility = if (prefs.showClockSection()) View.VISIBLE else View.GONE
        clockView.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        clockView.setTextColor(tokens.primaryTextColor)

        weatherInlineView.setTextColor(tokens.accentColor)
        val weatherCoords = prefs.getWeatherCity()
        if (prefs.showWeatherSection() && weatherCoords.isNotBlank()) {
            weatherInlineView.visibility = View.VISIBLE
            val cityPrefix = prefs.getWeatherCityLabel().let { if (it.isNotBlank()) "$it · " else "" }
            val cached = prefs.getCachedWeatherSummary()
            weatherInlineView.text = if (cached.isNotBlank()) "$cityPrefix$cached" else "${cityPrefix}Weather…"
            if (!lowRamPolicy.enabled) {
                WeatherRepository.fetchWeatherAsync(weatherCoords, prefs.isWeatherFahrenheit()) { summary ->
                    if (!summary.isNullOrBlank()) {
                        prefs.setCachedWeatherSummary(summary)
                        runOnUiThread { weatherInlineView.text = "$cityPrefix$summary" }
                    }
                }
            }
        } else {
            weatherInlineView.visibility = View.GONE
        }

        heroTitleView.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        heroTitleView.setTextColor(tokens.primaryTextColor)
        heroMetaView.setTextColor(tokens.secondaryTextColor)
        rebuildHeroActions()

        dockHeaderView.typeface = boldFont
        dockHeaderView.setTextColor(tokens.primaryTextColor)
        recentHeaderView.typeface = boldFont
        recentHeaderView.setTextColor(tokens.primaryTextColor)
        if (::watchNextHeaderView.isInitialized) {
            watchNextHeaderView.typeface = boldFont
            watchNextHeaderView.setTextColor(tokens.primaryTextColor)
        }
        gridHeaderView.typeface = boldFont
        gridHeaderView.setTextColor(tokens.primaryTextColor)

        refreshWatchNextRow()
        val glassOs = prefs.isGlassOsModeEnabled()
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        bodyCol.setPadding(if (glassOs) dp(88) else dp(24), if (glassOs) dp(80) else dp(66), dp(24), dp(18))

        navCenterScroll.visibility = if (glassOs) View.GONE else View.VISIBLE
        headerSpacerView.visibility = if (glassOs) View.VISIBLE else View.GONE
        rightUtilsRow.visibility = if (glassOs) View.GONE else View.VISIBLE
        glassOsDateView.visibility = if (glassOs) View.VISIBLE else View.GONE
        glassOsDateView.setTextColor(tokens.secondaryTextColor)
        if (glassOs) weatherInlineView.visibility = View.GONE
        glassOsStatusPill.visibility = if (glassOs) View.VISIBLE else View.GONE
        glassOsRail.visibility = if (glassOs) View.VISIBLE else View.GONE
        catScroll.visibility = if (glassOs && selectedNavSection != "APPS") View.GONE else View.VISIBLE
        glassOsNowPlayingCard.visibility = if (glassOs && selectedNavSection != "APPS") View.VISIBLE else View.GONE
        if (glassOs) {
            glassOsDockShell.setGlassChromeVisible(true)
            glassOsStatusPill.applyTheme(tokens, lowRamPolicy.enabled)
            glassOsStatusPill.setGlassBodyAlpha(if (tokens.isDark) 110 else 175)
            glassOsRail.applyTheme(tokens, lowRamPolicy.enabled)
            glassOsRail.setGlassBodyAlpha(if (tokens.isDark) 108 else 172)
            glassOsNowPlayingCard.applyTheme(tokens, lowRamPolicy.enabled)
            glassOsNowPlayingCard.setGlassBodyAlpha(if (tokens.isDark) 102 else 170)
            glassOsDockShell.applyTheme(tokens, lowRamPolicy.enabled)
            glassOsDockShell.setGlassBodyAlpha(if (tokens.isDark) 96 else 160)
            glassOsDockShell.setPadding(dp(12), dp(8), dp(12), dp(8))
            glassOsStatusPill.post { applySharedGlassBackdrop() }
            rebuildGlassOsStatusPill()
            rebuildGlassOsLeftRail()
            refreshGlassOsNowPlayingCard()
        } else {
            glassOsDockShell.setGlassChromeVisible(false)
            glassOsDockShell.setGlassBodyAlpha(0)
            glassOsDockShell.setPadding(0, 0, 0, 0)
            glassOsDockShell.background = null
        }

        rebuildNavigationAndActions()

        val cols = if (glassOs && prefs.getGridColumns() == 4) 5 else prefs.getGridColumns()
        val gm = appGridRecycler.layoutManager as? GridLayoutManager
        if (gm != null && gm.spanCount != cols) gm.spanCount = cols

        val iconSz = prefs.getIconSizeMode()
        val locked = prefs.getLockedPackages()
        val pinned = prefs.getPinnedPackages()
        dockAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, iconSz, locked, pinned, useGlassOsStyle = glassOs)
        recentAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, iconSz, locked, pinned, useGlassOsStyle = glassOs)
        gridAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, iconSz, locked, pinned, useGlassOsStyle = glassOs)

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

        // Preserve TextClock + Voice + Inputs + Search + Control Center
        rightUtilsRow.removeAllViews()
        rightUtilsRow.addView(clockView)
        if (prefs.isVoiceSearchEnabled()) {
            rightUtilsRow.addView(TvGlassUi.makeIconPill(this, "", TvIconKind.MIC, tokens, lowRamPolicy.enabled) {
                launchVoiceSearch()
            })
        }
        rightUtilsRow.addView(TvGlassUi.makeIconPill(this, "", TvIconKind.SCREENSAVER, tokens, lowRamPolicy.enabled) {
            TvTransitions.startActivitySmooth(this, Intent(this, ScreensaverActivity::class.java))
        })
        rightUtilsRow.addView(TvGlassUi.makeIconPill(this, "", TvIconKind.INPUTS, tokens, lowRamPolicy.enabled) {
            showInputsDrawer()
        })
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
        val glassOs = prefs.isGlassOsModeEnabled()
        val showHero = !glassOs && !forceAppsView &&
            prefs.isHeroShowcaseEnabled() &&
            layout != HomeLayoutMode.MINIMAL_GRID &&
            layout != HomeLayoutMode.FULL_DRAWER

        heroShowcaseStage.visibility = if (showHero) View.VISIBLE else View.GONE
        if (::catScroll.isInitialized) {
            catScroll.visibility = if (glassOs && !forceAppsView) View.GONE else View.VISIBLE
        }
        if (::glassOsNowPlayingCard.isInitialized) {
            glassOsNowPlayingCard.visibility = if (glassOs && !forceAppsView) View.VISIBLE else View.GONE
        }

        val showDock = !forceAppsView && prefs.showDockSection() && layout != HomeLayoutMode.MINIMAL_GRID && layout != HomeLayoutMode.FULL_DRAWER
        val showRecent = !forceAppsView && prefs.showRecentRow() && (layout == HomeLayoutMode.MODULAR || layout == HomeLayoutMode.CONTENT_DASHBOARD)
        val showGrid = forceAppsView || layout != HomeLayoutMode.HORIZONTAL_DOCK

        val dockHasItems = (dockAdapter?.itemCount ?: 0) > 0
        dockHeaderView.visibility = if (!glassOs && showDock && dockHasItems) View.VISIBLE else View.GONE
        glassOsDockShell.visibility = if (showDock && dockHasItems) View.VISIBLE else View.GONE
        dockRecycler.visibility = glassOsDockShell.visibility
        recentHeaderView.visibility = if (showRecent && (recentAdapter?.itemCount ?: 0) > 0) View.VISIBLE else View.GONE
        recentRecycler.visibility = recentHeaderView.visibility
        gridHeaderView.visibility = if (showGrid) View.VISIBLE else View.GONE
        appGridRecycler.visibility = if (showGrid) View.VISIBLE else View.GONE
    }

    private fun rebuildGlassOsStatusPill() {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        glassOsStatusRow.removeAllViews()

        val netOn = DeviceInfoProvider.readNetworkSummary(this) != "Offline"
        glassOsStatusRow.addView(ImageView(this).apply {
            setImageDrawable(TvVectorDrawable(TvIconKind.WIFI, if (netOn) tokens.primaryTextColor else 0x88CBD5E1.toInt()))
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(9) }
        })
        val btOn = runCatching {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()?.isEnabled == true
        }.getOrDefault(false)
        glassOsStatusRow.addView(ImageView(this).apply {
            setImageDrawable(TvVectorDrawable(TvIconKind.BLUETOOTH, if (btOn) tokens.primaryTextColor else 0x88CBD5E1.toInt()))
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(9) }
        })
        val cachedWeather = prefs.getCachedWeatherSummary()
        if (prefs.showWeatherSection() && cachedWeather.isNotBlank()) {
            val shortTemp = cachedWeather.substringBefore(" ")
            glassOsStatusRow.addView(TextView(this).apply {
                text = shortTemp
                textSize = 12f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(tokens.primaryTextColor)
                setPadding(0, 0, dp(9), 0)
            })
        }
        val clockMode = prefs.getClockFormatMode()
        glassOsStatusRow.addView(TextClock(this).apply {
            format12Hour = if (clockMode == "24H") "HH:mm" else "h:mm a"
            format24Hour = if (clockMode == "12H") "h:mm a" else "HH:mm"
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
        })
    }

    private fun rebuildGlassOsLeftRail() {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        glassOsRailCol.removeAllViews()
        val railItems = listOf(
            Triple(TvIconKind.HOME, selectedNavSection == "HOME") {
                selectedNavSection = "HOME"
                updateLayoutModeVisibility()
                rebuildGlassOsLeftRail()
            },
            Triple(TvIconKind.APPS_GRID, selectedNavSection == "APPS") {
                selectedNavSection = "APPS"
                updateLayoutModeVisibility()
                rebuildGlassOsLeftRail()
            },
            Triple(TvIconKind.LIVE_TV, false) { launchLiveTv() },
            Triple(TvIconKind.SCREENSAVER, false) {
                TvTransitions.startActivitySmooth(this, Intent(this, ScreensaverActivity::class.java))
            },
            Triple(TvIconKind.SEARCH, false) { showSearchOverlay() },
            Triple(TvIconKind.STUDIO, false) {
                launchWithPinIfNeeded { TvTransitions.startActivitySmooth(this, Intent(this, ThemeStudioActivity::class.java)) }
            },
            Triple(TvIconKind.DEVICE, false) { showToolsQuickDrawer() },
            Triple(TvIconKind.CONTROL_CENTER, false) { openControlCenter() }
        )
        railItems.forEachIndexed { idx, (icon, active, cb) ->
            val restBg = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (active) ColorUtils.setAlphaComponent(tokens.accentColor, 200) else Color.TRANSPARENT)
                if (active) setStroke((1f * d).toInt().coerceAtLeast(1), Color.argb(165, 255, 255, 255))
            }
            val focusBg = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ColorUtils.setAlphaComponent(tokens.accentColor, 235))
                setStroke((1.8f * d).toInt().coerceAtLeast(2), Color.WHITE)
            }
            val btn = FrameLayout(this).apply {
                isFocusable = true
                isClickable = true
                background = restBg
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                    if (idx < railItems.lastIndex) bottomMargin = dp(8)
                }
                addView(ImageView(this@HomeActivity).apply {
                    setImageDrawable(TvVectorDrawable(icon, if (active) Color.WHITE else 0xDDF8FAFC.toInt()))
                    layoutParams = FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
                })
                setOnFocusChangeListener { v, hasFocus ->
                    v.background = if (hasFocus) focusBg else restBg
                    v.animate().scaleX(if (hasFocus) 1.05f else 1f).scaleY(if (hasFocus) 1.05f else 1f).setDuration(110L).start()
                }
                setOnClickListener { cb() }
            }
            glassOsRailCol.addView(btn)
        }
    }

    private fun refreshGlassOsNowPlayingCard() {
        if (!::glassOsNowPlayingCard.isInitialized) return
        val np = ShibmaNowPlayingService.readCurrentMedia(this)
        if (np != null && np.title.isNotBlank()) {
            glassOsNpKicker.text = if (np.isPlaying) "NOW PLAYING" else "PAUSED"
            glassOsNpTitle.text = np.title
            glassOsNpSub.text = np.artist.ifBlank { "Tap OK to play or pause" }
            glassOsNpArtIcon.setImageDrawable(TvVectorDrawable(TvIconKind.MUSIC, Color.WHITE))
        } else {
            val app = focusedHeroApp
            glassOsNpKicker.text = if (app != null && app.packageName in prefs.getPinnedPackages()) "TOP SHELF" else "SPOTLIGHT"
            glassOsNpTitle.text = app?.label ?: "Shibma Launcher"
            glassOsNpSub.text = if (app != null) "v${app.versionName.ifBlank { "?" }} · OK to launch · Hold OK for options" else "Focus an app to preview"
            glassOsNpArtIcon.setImageDrawable(TvVectorDrawable(TvIconKind.LIVE_TV, Color.WHITE))
        }
    }

    private fun rebuildHeroActions() {
        val target = focusedHeroApp
        val isPinned = target != null && target.packageName in prefs.getPinnedPackages()
        heroCtaRow.removeAllViews()
        heroCtaRow.addView(
            TvGlassUi.makeIconPill(
                context = this,
                label = if (isPinned) "In Top Shelf" else "Add to Top Shelf",
                iconKind = TvIconKind.STAR,
                tokens = tokens,
                lowRam = lowRamPolicy.enabled,
                highlighted = isPinned
            ) {
                val app = focusedHeroApp ?: allDiscoveredApps.firstOrNull() ?: return@makeIconPill
                val nowPinned = prefs.togglePinnedPackage(app.packageName)
                Toast.makeText(
                    this,
                    if (nowPinned) "${app.label} added to Top Shelf" else "${app.label} removed from Top Shelf",
                    Toast.LENGTH_SHORT
                ).show()
                filterAndDisplayApps()
                rebuildHeroActions()
            }
        )
        heroCtaRow.addView(
            TvGlassUi.makeIconPill(this, "Options", TvIconKind.QUICK_SETTINGS, tokens, lowRamPolicy.enabled) {
                val app = focusedHeroApp ?: allDiscoveredApps.firstOrNull()
                if (app != null) showAppActionsDrawer(app) else openControlCenter()
            }
        )
    }

    private fun updateHeroSpotlight(entry: AppEntry, @Suppress("UNUSED_PARAMETER") banner: Bitmap?, @Suppress("UNUSED_PARAMETER") icon: Bitmap?, brandColor: Int) {
        val pkgChanged = focusedHeroApp?.packageName != entry.packageName
        focusedHeroApp = entry
        backdropView.setReactiveFocusAccent(brandColor, lowRamPolicy.enabled)
        val focused = currentFocus
        if (focused != null && rootFrame.width > 0 && rootFrame.height > 0 && ::shaderBackdropView.isInitialized) {
            val loc = IntArray(2)
            focused.getLocationInWindow(loc)
            val cx = (loc[0] + focused.width * 0.5f) / rootFrame.width.toFloat()
            val cy = (loc[1] + focused.height * 0.5f) / rootFrame.height.toFloat()
            shaderBackdropView.setFocusLight(cx, cy, brandColor)
        }

        val isPinned = entry.packageName in prefs.getPinnedPackages()
        val typeTag = if (isPinned) "★ Top Shelf" else if (entry.isTvLeanback) "Android TV" else "App"
        val sizeStr = if (entry.apkSizeMb > 0.1f) String.format(" · %.1f MB", entry.apkSizeMb) else ""
        heroTitleView.text = entry.label
        heroMetaView.text = "$typeTag · v${entry.versionName.ifBlank { "?" }}$sizeStr · Hold OK to Pin or Organize"
        if (prefs.isGlassOsModeEnabled()) refreshGlassOsNowPlayingCard()

        if (pkgChanged) {
            rebuildHeroActions()
            if (!tokens.reduceMotion && tokens.animationSpeed > 0f) {
                heroTitleView.alpha = 0.65f
                heroTitleView.animate().alpha(1f).setDuration(150L).start()
            }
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
            TvGlassUi.makeIconPill(this, "Folder", TvIconKind.PLUS, tokens, lowRamPolicy.enabled) {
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

        // Keep pinned apps strictly on the top row; Recently Used shows unpinned apps on the second row
        val recentList = recentOrder
            .filterNot { it in pinnedSet }
            .mapNotNull { pkg -> allDiscoveredApps.firstOrNull { it.packageName == pkg } }
        recentAdapter?.submitList(recentList)

        val activeProfile = prefs.getActiveProfile()
        val scopedApps = if (activeProfile.isKidsMode && activeProfile.restrictToPinnedInKids && dockList.isNotEmpty()) {
            dockList
        } else {
            allDiscoveredApps
        }
        val catFiltered = when (selectedCategoryFilter) {
            "ALL" -> scopedApps
            "TOP SHELF" -> dockList
            "RECENT" -> recentOrder.mapNotNull { pkg -> scopedApps.firstOrNull { it.packageName == pkg } }
            else -> {
                val pkgs = customCats[selectedCategoryFilter].orEmpty()
                scopedApps.filter { it.packageName in pkgs }
            }
        }

        val queryFiltered = if (searchFilter.isBlank()) {
            catFiltered
        } else {
            catFiltered.filter {
                it.label.contains(searchFilter, true) || it.packageName.contains(searchFilter, true)
            }
        }

        val customOrder = prefs.getCustomAppOrder()
        val pinnedRank = orderedPinned.withIndex().associate { it.value to it.index }
        val baseSorted = when (prefs.getSortOrder()) {
            AppSortOrder.NAME_ASC -> queryFiltered.sortedBy { it.label.lowercase() }
            AppSortOrder.NAME_DESC -> queryFiltered.sortedByDescending { it.label.lowercase() }
            AppSortOrder.RECENTLY_USED -> {
                val rank = recentOrder.withIndex().associate { it.value to it.index }
                queryFiltered.sortedBy { rank[it.packageName] ?: Int.MAX_VALUE }
            }
            AppSortOrder.RECENTLY_INSTALLED -> queryFiltered.sortedByDescending { it.firstInstallTime }
            AppSortOrder.CUSTOM -> {
                val rank = customOrder.withIndex().associate { it.value to it.index }
                queryFiltered.sortedWith(compareBy<AppEntry>({ rank[it.packageName] ?: Int.MAX_VALUE }, { it.label.lowercase() }))
            }
        }
        // When Top Shelf row is hidden (Apps tab / Minimal Grid / Full Drawer), keep pinned apps at the top
        val dockVisibleNow = selectedNavSection != "APPS" &&
            prefs.showDockSection() &&
            prefs.getLayoutMode() != HomeLayoutMode.MINIMAL_GRID &&
            prefs.getLayoutMode() != HomeLayoutMode.FULL_DRAWER &&
            dockList.isNotEmpty()
        val sorted = if (!dockVisibleNow && pinnedSet.isNotEmpty() && selectedCategoryFilter == "ALL") {
            baseSorted.sortedBy { pinnedRank[it.packageName] ?: Int.MAX_VALUE }
        } else {
            baseSorted
        }

        val glassOs = prefs.isGlassOsModeEnabled()
        dockAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, prefs.getIconSizeMode(), prefs.getLockedPackages(), pinnedSet, useGlassOsStyle = glassOs)
        recentAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, prefs.getIconSizeMode(), prefs.getLockedPackages(), pinnedSet, useGlassOsStyle = glassOs)
        gridAdapter?.updateVisuals(tokens, lowRamPolicy.enabled, prefs.getIconSizeMode(), prefs.getLockedPackages(), pinnedSet, useGlassOsStyle = glassOs)
        gridAdapter?.submitList(sorted)

        val searchNote = if (searchFilter.isNotBlank()) " · Filter: \"$searchFilter\"" else ""
        gridHeaderView.text = "Applications (${sorted.size})$searchNote"
        updateLayoutModeVisibility()
    }

    private fun openControlCenter() {
        if (prefs.isGlassOsModeEnabled()) {
            GlassOsControlCenter.show(
                activity = this,
                rootFrame = rootFrame,
                contentLayer = contentLayer,
                prefs = prefs,
                tokens = tokens,
                lowRam = lowRamPolicy.enabled,
                spotlightApp = focusedHeroApp,
                onLaunchLiveTv = { launchLiveTv() },
                onOpenInputsDrawer = { showInputsDrawer() },
                onWithPin = { action -> launchWithPinIfNeeded(action) },
                onRestartBridge = { startOrStopCaroBridge() },
                onOverlayOpenChanged = { isOpen ->
                    if (isOpen) {
                        if (::shaderBackdropView.isInitialized) shaderBackdropView.onPause()
                        if (::airMouseOverlay.isInitialized) {
                            airMouseOverlay.bringToFront()
                        }
                    } else {
                        if (::shaderBackdropView.isInitialized) shaderBackdropView.onResume()
                    }
                },
                onPreferencesChanged = {
                    loadResolvedThemeAndPolicy()
                    applyCurrentConfigurationToUi()
                    scheduleSleepTimerTick()
                }
            )
            return
        }
        TvControlCenter.show(
            activity = this,
            drawerHost = drawerHost,
            prefs = prefs,
            tokens = tokens,
            lowRam = lowRamPolicy.enabled,
            onLaunchLiveTv = { launchLiveTv() },
            onOpenInputsDrawer = { showInputsDrawer() },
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
                DrawerActionItem("Remote & Air Mouse", "Prism/Dot cursor & Universal / CARO UDP bridge", TvIconKind.REMOTE) {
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
        val a11y = ShibmaAirMouseAccessibilityService.instance
        if (a11y != null) {
            a11y.syncConfig()
            ShibmaAirMouseAccessibilityService.foregroundHandler = ShibmaAirMouseAccessibilityService.ForegroundPacketHandler { pkt, px, py ->
                handleGlobalBridgePacketInHome(pkt, px, py)
            }
            if (a11y.isOwningCaroBridge()) return
        } else {
            ShibmaAirMouseAccessibilityService.foregroundHandler = null
        }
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
        val pos = airMouseOverlay.currentPosition() ?: return
        processBridgeActionsAt(packet, pos.first, pos.second, isLocalOverlay = true)
    }

    private fun handleGlobalBridgePacketInHome(packet: CaroInputPacket, winX: Float, winY: Float): Boolean {
        resetScreensaverTimer()
        processBridgeActionsAt(packet, winX, winY, isLocalOverlay = false)
        return true
    }

    private fun processBridgeActionsAt(packet: CaroInputPacket, winX: Float, winY: Float, isLocalOverlay: Boolean) {
        if (packet.dx != 0f || packet.dy != 0f) {
            val now = SystemClock.uptimeMillis()
            if (now - lastHoverDispatchMs >= 16L &&
                (kotlin.math.abs(winX - lastHoverRawX) >= 3f || kotlin.math.abs(winY - lastHoverRawY) >= 3f)
            ) {
                lastHoverDispatchMs = now
                lastHoverRawX = winX
                lastHoverRawY = winY
                val hoverTargetRoot = (rootFrame.findViewWithTag<View>("glass_os_control_center_overlay") as? ViewGroup)
                    ?: (drawerHost.getActiveOverlay() as? ViewGroup)
                    ?: contentLayer
                hoveredView = TvHoverHitTester.updateHoverAtWindowPos(hoverTargetRoot, winX, winY, focusOverlay, hoveredView)
            }
        }

        when (packet.gesture?.lowercase()) {
            "back" -> {
                if (drawerHost.isOpen()) drawerHost.dismiss() else if (dpadGrabApp != null) finishDpadGrab(dpadGrabApp!!)
                return
            }
            "home" -> {
                drawerHost.dismiss()
                selectedNavSection = "HOME"
                navCapsule.setActiveIndex(0, navTabs)
                updateLayoutModeVisibility()
                if (::bodyScroll.isInitialized) bodyScroll.smoothScrollTo(0, 0)
                return
            }
            "menu" -> {
                if (drawerHost.isOpen()) drawerHost.dismiss() else openControlCenter()
                return
            }
        }

        // Live Hold & Drag over Shibma Home (or UI sliders/scrolls) via UDP Air Mouse
        if (packet.dragActive == true && !udpDragHeld) {
            udpDragHeld = true
            if (isLocalOverlay) airMouseOverlay.setDragging(true)
            val hit = if (!drawerHost.isOpen()) findAppTileAtWindowPos(winX, winY) else null
            if (hit != null) {
                beginPointerDrag(hit.second, winX, winY)
            } else {
                pendingBridgeTouchDownTime = SystemClock.uptimeMillis()
                val down = MotionEvent.obtain(pendingBridgeTouchDownTime, pendingBridgeTouchDownTime, MotionEvent.ACTION_DOWN, winX, winY, 0)
                window.decorView.dispatchTouchEvent(down)
                down.recycle()
            }
        } else if (udpDragHeld && (packet.dx != 0f || packet.dy != 0f)) {
            val dragging = activePointerDragApp
            if (dragging != null) {
                updatePointerDrag(dragging, winX, winY)
            } else {
                val move = MotionEvent.obtain(pendingBridgeTouchDownTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, winX, winY, 0)
                window.decorView.dispatchTouchEvent(move)
                move.recycle()
            }
        } else if (packet.dragActive == false && udpDragHeld) {
            udpDragHeld = false
            if (isLocalOverlay) airMouseOverlay.setDragging(false)
            val dragging = activePointerDragApp
            if (dragging != null) {
                finishPointerDrag(dragging, winX, winY, canceled = false)
            } else {
                val up = MotionEvent.obtain(pendingBridgeTouchDownTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, winX, winY, 0)
                window.decorView.dispatchTouchEvent(up)
                up.recycle()
            }
            return
        }

        if (packet.primaryClick) {
            val now = SystemClock.uptimeMillis()
            val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, winX, winY, 0)
            val up = MotionEvent.obtain(now, now + 35L, MotionEvent.ACTION_UP, winX, winY, 0)
            window.decorView.dispatchTouchEvent(down)
            window.decorView.dispatchTouchEvent(up)
            down.recycle()
            up.recycle()
        }
        if (packet.secondaryClick) {
            if (drawerHost.isOpen()) drawerHost.dismiss()
            else if (searchFilter.isNotBlank()) { searchFilter = ""; filterAndDisplayApps() }
            else if (selectedCategoryFilter != "ALL") { selectedCategoryFilter = "ALL"; rebuildCategoryChips(); filterAndDisplayApps() }
        }
        if (packet.scrollVertical != 0f && ::bodyScroll.isInitialized) {
            val deltaY = -(packet.scrollVertical * 95f).toInt()
            val overlay = drawerHost.getActiveOverlay() as? ViewGroup
            val drawerScroll = findFirstScrollView(overlay)
            if (drawerScroll != null) drawerScroll.smoothScrollBy(0, deltaY)
            else bodyScroll.smoothScrollBy(0, deltaY)
        }
        if (packet.scrollHorizontal != 0f) {
            val step = -(packet.scrollHorizontal * 120f).toInt()
            when {
                hoveredView != null && isDescendant(hoveredView!!, dockRecycler) -> dockRecycler.smoothScrollBy(step, 0)
                hoveredView != null && isDescendant(hoveredView!!, recentRecycler) -> recentRecycler.smoothScrollBy(step, 0)
                else -> appGridRecycler.smoothScrollBy(step, 0)
            }
        }
    }

    private fun findFirstScrollView(vg: ViewGroup?): ScrollView? {
        if (vg == null) return null
        for (i in 0 until vg.childCount) {
            val ch = vg.getChildAt(i)
            if (ch is ScrollView) return ch
            if (ch is ViewGroup) findFirstScrollView(ch)?.let { return it }
        }
        return null
    }

    private fun isDescendant(view: View, ancestor: View): Boolean {
        var cur: Any? = view
        while (cur is View) {
            if (cur === ancestor) return true
            cur = cur.parent
        }
        return false
    }

    private fun findAppTileAtWindowPos(winX: Float, winY: Float): Pair<LiquidGlassCardView, AppEntry>? {
        val hit = TvHoverHitTester.findTopClickableCard(contentLayer, winX, winY) as? LiquidGlassCardView ?: return null
        val app = hit.tag as? AppEntry ?: return null
        return hit to app
    }

    private fun isPointInPinDropZone(winX: Float, winY: Float): Boolean {
        val loc = IntArray(2)
        if (dragBannerCard.visibility == View.VISIBLE) {
            dragBannerCard.getLocationInWindow(loc)
            val pad = (18 * resources.displayMetrics.density).toInt()
            if (winX >= loc[0] - pad && winX <= loc[0] + dragBannerCard.width + pad &&
                winY >= loc[1] - pad && winY <= loc[1] + dragBannerCard.height + pad
            ) return true
        }
        if (dockRecycler.visibility == View.VISIBLE) {
            dockRecycler.getLocationInWindow(loc)
            if (winX >= loc[0] && winX <= loc[0] + dockRecycler.width &&
                winY >= loc[1] && winY <= loc[1] + dockRecycler.height
            ) return true
        }
        return false
    }

    private fun beginPointerDrag(app: AppEntry, winX: Float, winY: Float) {
        activePointerDragApp = app
        dockAdapter?.setDraggedPackage(app.packageName)
        gridAdapter?.setDraggedPackage(app.packageName)

        dragBannerLabel.text = "✋ Drag '${app.label}' — Drop on Top Shelf above to ★ Pin, or release on tile to reorder"
        dragBannerCard.setBrandTintColor(tokens.accentColor)
        dragBannerCard.visibility = View.VISIBLE

        dragGhostLabel.text = app.label
        dragGhostCard.setBrandTintColor(tokens.accentColor)
        dragGhostCard.visibility = View.VISIBLE
        positionGhostCard(winX, winY)
    }

    private fun positionGhostCard(winX: Float, winY: Float) {
        val loc = IntArray(2)
        rootFrame.getLocationInWindow(loc)
        dragGhostCard.translationX = (winX - loc[0] - dragGhostCard.width * 0.5f)
        dragGhostCard.translationY = (winY - loc[1] - dragGhostCard.height * 0.5f)
    }

    private fun updatePointerDrag(app: AppEntry, winX: Float, winY: Float) {
        positionGhostCard(winX, winY)
        val overPin = isPointInPinDropZone(winX, winY)
        val alreadyPinned = app.packageName in prefs.getPinnedPackages()
        if (overPin) {
            dragBannerCard.setBrandTintColor(0xFF10B981.toInt())
            dragBannerLabel.text = if (alreadyPinned) "★ Release to keep '${app.label}' on Top Shelf" else "★ Release now to PIN '${app.label}' to Top Shelf!"
        } else {
            dragBannerCard.setBrandTintColor(tokens.accentColor)
            val targetHit = findAppTileAtWindowPos(winX, winY)
            if (targetHit != null && targetHit.second.packageName != app.packageName) {
                val targetApp = targetHit.second
                val visible = gridAdapter?.currentItems()?.map { it.packageName }.orEmpty()
                if (targetApp.packageName in visible && app.packageName in visible) {
                    prefs.reorderAppRelative(app.packageName, targetApp.packageName, visible)
                    filterAndDisplayApps()
                }
                dragBannerLabel.text = "↔ Swap '${app.label}' with '${targetApp.label}'"
            } else {
                dragBannerLabel.text = "✋ Drag '${app.label}' — Drop here to ★ Pin, or release in place for Pin / Options"
            }
        }
    }

    private fun finishPointerDrag(app: AppEntry, winX: Float, winY: Float, canceled: Boolean) {
        val overPin = !canceled && isPointInPinDropZone(winX, winY)
        val totalMoved = kotlin.math.hypot(winX - pointerDownX, winY - pointerDownY)
        endActiveDragVisuals()
        if (canceled) return

        if (overPin) {
            val isPinned = app.packageName in prefs.getPinnedPackages()
            if (!isPinned) {
                prefs.togglePinnedPackage(app.packageName)
                Toast.makeText(this, "★ Pinned ${app.label} to Top Shelf", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "${app.label} is already on Top Shelf", Toast.LENGTH_SHORT).show()
            }
            filterAndDisplayApps()
            rebuildHeroActions()
        } else if (totalMoved < 16f * resources.displayMetrics.density) {
            // Held firmly in place without dragging away -> Hold-to-Pin / App Actions menu!
            showAppActionsDrawer(app)
        } else {
            Toast.makeText(this, "Saved custom arrangement", Toast.LENGTH_SHORT).show()
            rebuildCategoryChips()
        }
    }

    private fun endActiveDragVisuals() {
        activePointerDragApp = null
        dockAdapter?.setDraggedPackage(null)
        gridAdapter?.setDraggedPackage(null)
        if (::dragBannerCard.isInitialized) dragBannerCard.visibility = View.GONE
        if (::dragGhostCard.isInitialized) dragGhostCard.visibility = View.GONE
    }

    private fun startDpadGrabMode(entry: AppEntry) {
        dpadGrabApp = entry
        dockAdapter?.setDraggedPackage(entry.packageName)
        gridAdapter?.setDraggedPackage(entry.packageName)
        dragBannerCard.setBrandTintColor(tokens.accentColor)
        dragBannerLabel.text = "✋ Grabbed '${entry.label}' — ◀ ▶ ▲ ▼ to Move (▲ Top to ★ Pin) · OK to Drop"
        dragBannerCard.visibility = View.VISIBLE
    }

    private fun handleDpadGrabStep(app: AppEntry, keyCode: Int) {
        val visible = gridAdapter?.currentItems()?.map { it.packageName }.orEmpty()
        val idx = visible.indexOf(app.packageName)
        if (idx < 0) return
        val cols = prefs.getGridColumns().coerceAtLeast(1)
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (idx < cols) {
                    val isPinned = app.packageName in prefs.getPinnedPackages()
                    if (!isPinned) {
                        prefs.togglePinnedPackage(app.packageName)
                        filterAndDisplayApps()
                        rebuildHeroActions()
                    }
                    Toast.makeText(this, "★ ${app.label} pinned to Top Shelf", Toast.LENGTH_SHORT).show()
                    finishDpadGrab(app)
                    return
                }
                val targetPkg = visible[(idx - cols).coerceAtLeast(0)]
                prefs.reorderAppRelative(app.packageName, targetPkg, visible)
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                val targetPkg = visible[(idx + cols).coerceAtMost(visible.lastIndex)]
                prefs.reorderAppRelative(app.packageName, targetPkg, visible)
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                val targetPkg = visible[(idx - 1).coerceAtLeast(0)]
                prefs.reorderAppRelative(app.packageName, targetPkg, visible)
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                val targetPkg = visible[(idx + 1).coerceAtMost(visible.lastIndex)]
                prefs.reorderAppRelative(app.packageName, targetPkg, visible)
            }
        }
        filterAndDisplayApps()
        rebuildCategoryChips()
        focusTileByPackage(app.packageName)
    }

    private fun finishDpadGrab(app: AppEntry) {
        dpadGrabApp = null
        dockAdapter?.setDraggedPackage(null)
        gridAdapter?.setDraggedPackage(null)
        dragBannerCard.visibility = View.GONE
        focusTileByPackage(app.packageName)
        Toast.makeText(this, "Placed ${app.label}", Toast.LENGTH_SHORT).show()
    }

    private fun focusTileByPackage(pkg: String) {
        appGridRecycler.post {
            for (i in 0 until appGridRecycler.childCount) {
                val child = appGridRecycler.getChildAt(i)
                val match = child.findViewWithTag<View>(pkg) ?: findViewForAppPackage(child, pkg)
                if (match != null) {
                    match.requestFocus()
                    break
                }
            }
        }
    }

    private fun findViewForAppPackage(view: View, pkg: String): View? {
        if ((view.tag as? AppEntry)?.packageName == pkg) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findViewForAppPackage(view.getChildAt(i), pkg)?.let { return it }
            }
        }
        return null
    }

    private fun applySharedGlassBackdrop() {
        val wp = decodedWallpaper
        if (wp == null || wp.isRecycled || tokens.lowRamMode) {
            glassOsStatusPill.setPrecomputedFrostedBitmap(null, false)
            glassOsRail.setPrecomputedFrostedBitmap(null, false)
            glassOsNowPlayingCard.setPrecomputedFrostedBitmap(null, false)
            glassOsDockShell.setPrecomputedFrostedBitmap(null, false)
            return
        }
        val key = "$cachedWallpaperKey|${tokens.isDark}"
        if (key != sharedGlassBackdropKey || sharedGlassBackdropBmp == null || sharedGlassBackdropBmp?.isRecycled == true) {
            val prev = sharedGlassBackdropBmp
            val scaled = Bitmap.createScaledBitmap(wp, 160, 90, true)
            val blurTarget = if (scaled.config == Bitmap.Config.ARGB_8888) {
                scaled
            } else {
                scaled.copy(Bitmap.Config.ARGB_8888, true).also { scaled.recycle() }
            }
            val blurred = RealGlassBackdropEngine.blurBitmapInPlace(this, blurTarget, 14f)
            sharedGlassBackdropBmp = blurred
            sharedGlassBackdropKey = key
            if (prev != null && prev !== blurred) prev.recycle()
        }
        val shared = sharedGlassBackdropBmp
        glassOsStatusPill.setPrecomputedFrostedBitmap(shared, takeOwnership = false)
        glassOsRail.setPrecomputedFrostedBitmap(shared, takeOwnership = false)
        glassOsNowPlayingCard.setPrecomputedFrostedBitmap(shared, takeOwnership = false)
        glassOsDockShell.setPrecomputedFrostedBitmap(shared, takeOwnership = false)
    }

    private fun resetScreensaverTimer() {
        idleHandler.removeCallbacks(screensaverRunnable)
        idleHandler.removeCallbacks(idleFadeRunnable)
        if (isChromeIdleFaded) {
            isChromeIdleFaded = false
            bodyScroll.animate().alpha(1f).setDuration(220L).start()
            headerRow.animate().alpha(1f).setDuration(220L).start()
            glassOsRail.animate().alpha(1f).setDuration(220L).start()
        }
        if (prefs.isIdleChromeFadeEnabled()) {
            idleHandler.postDelayed(idleFadeRunnable, 18_000L)
        }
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
        val intent = appRepo.findLiveTvIntent(prefs.getPreferredLiveTvPackage())
        if (intent != null) {
            runCatching { startActivity(intent) }.onFailure {
                Toast.makeText(this, "Unable to open Live TV activity", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "No Live TV app found — choose an override in Studio → Universal TV", Toast.LENGTH_LONG).show()
        }
    }

    private fun showInputsDrawer() {
        val inputs = appRepo.discoverTvInputs()
        val items = ArrayList<DrawerActionItem>()
        val liveIntent = appRepo.findLiveTvIntent(prefs.getPreferredLiveTvPackage())
        if (liveIntent != null) {
            items.add(DrawerActionItem("Live TV", "Default tuner / Live TV app", TvIconKind.LIVE_TV, selected = true) {
                runCatching { startActivity(liveIntent) }
            })
        }
        inputs.forEach { inp ->
            items.add(DrawerActionItem("${inp.label} (${inp.typeLabel})", inp.id, TvIconKind.INPUTS) {
                runCatching { startActivity(inp.launchIntent) }
                    .onFailure { Toast.makeText(this, "Could not switch to ${inp.label}", Toast.LENGTH_SHORT).show() }
            })
        }
        if (items.isEmpty()) {
            items.add(DrawerActionItem("Open Stock OEM Launcher", "Use vendor launcher if HDMI inputs are built in", TvIconKind.STOCK_HOME) {
                StockLauncherGuard.launchOriginalLauncher(this)
            })
            items.add(DrawerActionItem("Choose Live TV Override in Studio", "Pick any installed TV / IPTV app", TvIconKind.STUDIO) {
                TvTransitions.startActivitySmooth(this, Intent(this, ThemeStudioActivity::class.java))
            })
        }
        drawerHost.showDrawer("TV Inputs & Live TV", "Auto-detected HDMI, AV & Tuner sources", tokens, lowRamPolicy.enabled, items)
    }

    private fun launchVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say an app name to find…")
        }
        runCatching { voiceSearchLauncher.launch(intent) }
            .onFailure {
                Toast.makeText(this, "No voice recognizer installed — opening text search", Toast.LENGTH_SHORT).show()
                showSearchOverlay()
            }
    }

    private fun refreshWatchNextRow() {
        if (!::watchNextRow.isInitialized || !::watchNextScroll.isInitialized) return
        if (!prefs.isWatchNextEnabled() || selectedNavSection == "APPS") {
            watchNextHeaderView.visibility = View.GONE
            watchNextScroll.visibility = View.GONE
            return
        }
        val items = WatchNextRepository.loadWatchNext(this, maxItems = 8)
        watchNextRow.removeAllViews()
        if (items.isEmpty()) {
            watchNextHeaderView.visibility = View.GONE
            watchNextScroll.visibility = View.GONE
            return
        }
        items.forEach { entry ->
            watchNextRow.addView(
                TvGlassUi.makeIconPill(this, entry.title.take(26), TvIconKind.LIVE_TV, tokens, lowRamPolicy.enabled) {
                    if (!WatchNextRepository.launchEntry(this, entry)) {
                        Toast.makeText(this, "Cannot resume ${entry.title}", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
        watchNextHeaderView.visibility = View.VISIBLE
        watchNextScroll.visibility = View.VISIBLE
    }

    private fun showFirstRunSetupWizard() {
        val snap = LowRamMonitor.readSnapshot(this)
        val tierName = snap.hardwareTier.displayName
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        drawerHost.showCustomSheet(widthDp = 460, tokens = tokens, lowRam = lowRamPolicy.enabled) { col, close ->
            col.addView(TextView(this).apply {
                text = "Welcome to Shibma Launcher 2.0"
                textSize = 21f
                typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
                setTextColor(tokens.primaryTextColor)
            })
            col.addView(TextView(this).apply {
                text = "Universal Android TV setup · Detected: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\nHardware Tier: $tierName (${snap.totalRamMb} MB RAM)"
                textSize = 12f
                setTextColor(tokens.secondaryTextColor)
                setPadding(0, dp(4), 0, dp(12))
            })
            col.addView(TextView(this).apply {
                text = StockLauncherGuard.getOemHomeGuidance(android.os.Build.MANUFACTURER)
                textSize = 11.5f
                setTextColor(tokens.secondaryTextColor)
                setPadding(0, 0, 0, dp(12))
            })
            var firstFocus: View? = null
            val shaderChoices = listOf(
                ShaderTheme.OFF to "Alpine Peaks (Fast Static Default)",
                ShaderTheme.AURORA_BOREALIS to "Aurora Borealis (Live GPU Shader)",
                ShaderTheme.LIQUID_CAUSTICS to "Liquid Caustics (Live GPU Shader)",
                ShaderTheme.RAIN_GLASS to "Rain on Glass (Live GPU Shader)"
            )
            shaderChoices.forEach { (st, lbl) ->
                val row = TvGlassUi.makeActionRowCard(this, lbl, st.subtitle, if (st == ShaderTheme.OFF) TvIconKind.DISPLAY else TvIconKind.SHADER, tokens.shader.theme == st, tokens, lowRamPolicy.enabled) {
                    val cfg = prefs.getThemeConfig()
                    prefs.saveThemeConfig(cfg.copy(shader = cfg.shader.copy(theme = st)))
                    prefs.setFirstRunCompleted(true)
                    close()
                    loadResolvedThemeAndPolicy()
                    applyCurrentConfigurationToUi()
                }
                if (firstFocus == null) firstFocus = row
                col.addView(row)
            }
            col.addView(TvGlassUi.makeActionRowCard(this, "Skip & Start Using Shibma", "You can customize shaders, overscan, weather & Live TV anytime in Studio", TvIconKind.CHECK, false, tokens, lowRamPolicy.enabled) {
                prefs.setFirstRunCompleted(true)
                close()
            })
            firstFocus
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
                title = if (isPinned) "Remove from Top Shelf" else "★ Add to Top Shelf",
                subtitle = if (isPinned) "Unpin from featured Top Shelf dock" else "Pin to featured Apple TV Top Shelf dock",
                icon = TvIconKind.STAR,
                selected = isPinned
            ) {
                prefs.togglePinnedPackage(entry.packageName)
                filterAndDisplayApps()
                rebuildHeroActions()
            }
        )
        if (isPinned) {
            list.add(
                DrawerActionItem("Move Left on Top Shelf", "Shift position earlier on Home dock", TvIconKind.MOVE_LEFT, keepOpenOnClick = true) {
                    prefs.movePinnedPackage(entry.packageName, -1)
                    filterAndDisplayApps()
                }
            )
            list.add(
                DrawerActionItem("Move Right on Top Shelf", "Shift position later on Home dock", TvIconKind.MOVE_RIGHT, keepOpenOnClick = true) {
                    prefs.movePinnedPackage(entry.packageName, +1)
                    filterAndDisplayApps()
                }
            )
        }
        list.add(
            DrawerActionItem("Grab & Move App Tile", "Reorder in grid or move to Top Shelf with D-pad / Air Mouse", TvIconKind.APPS_GRID) {
                startDpadGrabMode(entry)
            }
        )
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
