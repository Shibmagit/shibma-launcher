package com.shibma.launcher.feature.home

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemePreset
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.system.AppDiscoveryRepository
import com.shibma.launcher.core.system.AppEntry
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.LowRamPolicy
import com.shibma.launcher.core.system.StockLauncherGuard
import com.shibma.launcher.feature.devicentre.DeviceCentreActivity
import com.shibma.launcher.feature.remote.AirMouseOverlayView
import com.shibma.launcher.feature.store.ShibmaStoreActivity

/**
 * Shibma Launcher Phase 1 Home screen:
 * - Native Android Views + RecyclerView for 1 GB RAM / Android 7.1.2 (1280x720) boxes
 * - Top Liquid Glass dashboard bar (Live TV, Theme Cycle, Shibma Store, Device Centre, Settings)
 * - Favorite/Pinned Dock + D-pad focusable App Grid
 * - Built-in AirMouseOverlayView for standard / HID / future CARO air-mouse events
 */
class HomeActivity : AppCompatActivity() {

    private lateinit var prefs: LauncherPreferences
    private lateinit var appRepo: AppDiscoveryRepository
    private lateinit var lowRamPolicy: LowRamPolicy
    private lateinit var tokens: ThemeTokens

    private lateinit var rootFrame: FrameLayout
    private lateinit var dashboardBar: LiquidGlassCardView
    private lateinit var statusLineView: TextView
    private lateinit var dockHeaderView: TextView
    private lateinit var dockRecycler: RecyclerView
    private lateinit var gridHeaderView: TextView
    private lateinit var appGridRecycler: RecyclerView
    private lateinit var airMouseOverlay: AirMouseOverlayView

    private var dockAdapter: AppTileAdapter? = null
    private var gridAdapter: AppTileAdapter? = null
    private var allApps: List<AppEntry> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = LauncherPreferences(this)
        appRepo = AppDiscoveryRepository(this)
        val snap = LowRamMonitor.readSnapshot(this)
        lowRamPolicy = LowRamMonitor.policyFor(snap.lowRamRecommended)
        tokens = ThemeEngine.resolve(
            preset = prefs.getThemePreset(),
            isDark = prefs.isDarkMode(),
            lowRamMode = lowRamPolicy.enabled
        )

        buildUi()
        refreshDashboardTelemetry()
        reloadApps()
    }

    override fun onResume() {
        super.onResume()
        refreshDashboardTelemetry()
    }

    override fun onDestroy() {
        dockAdapter?.shutdown()
        gridAdapter?.shutdown()
        super.onDestroy()
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (::airMouseOverlay.isInitialized && airMouseOverlay.onGenericPointerMove(ev)) {
            return super.dispatchGenericMotionEvent(ev)
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun buildUi() {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(tokens.backgroundColor)
        }

        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(18), dp(24), dp(14))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // 1. Top Liquid Glass Dashboard Bar
        dashboardBar = LiquidGlassCardView(this).apply {
            setCornerRadiusDp(18f)
            applyTheme(tokens, lowRamPolicy.enabled)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }

        val dashRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val brandBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val clock = TextClock(this).apply {
            format12Hour = "h:mm a · EEE, MMM d"
            format24Hour = "HH:mm · EEE, MMM d"
            textSize = 18f
            setTextColor(tokens.primaryTextColor)
        }
        statusLineView = TextView(this).apply {
            textSize = 12f
            setTextColor(tokens.secondaryTextColor)
        }
        brandBlock.addView(clock)
        brandBlock.addView(statusLineView)
        dashRow.addView(brandBlock)

        dashRow.addView(buildDashAction("Live TV") { launchLiveTv() })
        dashRow.addView(buildDashAction("Theme") { cycleThemePreset() })
        dashRow.addView(buildDashAction("Store") {
            startActivity(Intent(this, ShibmaStoreActivity::class.java))
        })
        dashRow.addView(buildDashAction("Device") {
            startActivity(Intent(this, DeviceCentreActivity::class.java))
        })
        dashRow.addView(buildDashAction("Settings") {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        })

        dashboardBar.addView(dashRow)
        mainColumn.addView(dashboardBar)

        // 2. Pinned / Favorite Dock
        dockHeaderView = TextView(this).apply {
            text = "Pinned Dock"
            textSize = 13f
            setTextColor(tokens.secondaryTextColor)
            setPadding(dp(4), 0, 0, dp(4))
            visibility = View.GONE
        }
        mainColumn.addView(dockHeaderView)

        val iconCache = LowRamMonitor.getOrCreateIconCache(lowRamPolicy.iconCacheSizeKb)
        dockAdapter = AppTileAdapter(
            context = this,
            compactDockMode = true,
            tokens = tokens,
            lowRamMode = lowRamPolicy.enabled,
            maxIconPx = lowRamPolicy.maxIconPx,
            iconCache = iconCache,
            onAppClick = { launchApp(it) },
            onAppLongClick = { showAppActionsDialog(it) }
        )

        dockRecycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@HomeActivity, RecyclerView.HORIZONTAL, false)
            adapter = dockAdapter
            setItemViewCacheSize(lowRamPolicy.recyclerItemCacheSize)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        mainColumn.addView(dockRecycler)

        // 3. Installed Applications Grid
        gridHeaderView = TextView(this).apply {
            text = "Applications (Long-press OK for Pin / Hide)"
            textSize = 13f
            setTextColor(tokens.secondaryTextColor)
            setPadding(dp(4), 0, 0, dp(4))
        }
        mainColumn.addView(gridHeaderView)

        gridAdapter = AppTileAdapter(
            context = this,
            compactDockMode = false,
            tokens = tokens,
            lowRamMode = lowRamPolicy.enabled,
            maxIconPx = lowRamPolicy.maxIconPx,
            iconCache = iconCache,
            onAppClick = { launchApp(it) },
            onAppLongClick = { showAppActionsDialog(it) }
        )

        appGridRecycler = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@HomeActivity, lowRamPolicy.gridColumns)
            adapter = gridAdapter
            setItemViewCacheSize(lowRamPolicy.recyclerItemCacheSize)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        mainColumn.addView(appGridRecycler)

        rootFrame.addView(mainColumn)

        // 4. Air Mouse Overlay sits calmly above everything (zero draw cost when idle)
        airMouseOverlay = AirMouseOverlayView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        rootFrame.addView(airMouseOverlay)

        setContentView(rootFrame)
    }

    private fun buildDashAction(label: String, onClick: () -> Unit): LiquidGlassCardView {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        return LiquidGlassCardView(this).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(12f)
            applyTheme(tokens, lowRamPolicy.enabled)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(8) }
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnClickListener { onClick() }
            addView(TextView(context).apply {
                text = label
                textSize = 12.5f
                setTextColor(tokens.accentColor)
            })
        }
    }

    private fun refreshDashboardTelemetry() {
        val mem = LowRamMonitor.readSnapshot(this)
        val net = DeviceInfoProvider.readNetworkSummary(this)
        val ramModeLabel = if (lowRamPolicy.enabled) "Low RAM Active" else "Standard"
        statusLineView.text =
            "Shibma • ${tokens.preset.displayName} • $net • ${mem.availableRamMb}/${mem.totalRamMb} MB RAM ($ramModeLabel)"
    }

    private fun reloadApps() {
        appRepo.loadInstalledAppsAsync(hiddenPackages = prefs.getHiddenPackages()) { discovered ->
            runOnUiThread {
                allApps = discovered
                val pinned = prefs.getPinnedPackages()
                val dockList = discovered.filter { it.packageName in pinned }
                dockAdapter?.submitList(dockList)
                dockHeaderView.visibility = if (dockList.isNotEmpty()) View.VISIBLE else View.GONE
                dockRecycler.visibility = if (dockList.isNotEmpty()) View.VISIBLE else View.GONE
                gridAdapter?.submitList(discovered)
            }
        }
    }

    private fun cycleThemePreset() {
        val all = ThemePreset.entries
        val next = all[(all.indexOf(tokens.preset) + 1) % all.size]
        prefs.setThemePreset(next)
        tokens = ThemeEngine.resolve(
            preset = next,
            isDark = prefs.isDarkMode(),
            lowRamMode = lowRamPolicy.enabled
        )
        rootFrame.setBackgroundColor(tokens.backgroundColor)
        dashboardBar.applyTheme(tokens, lowRamPolicy.enabled)
        statusLineView.setTextColor(tokens.secondaryTextColor)
        dockHeaderView.setTextColor(tokens.secondaryTextColor)
        gridHeaderView.setTextColor(tokens.secondaryTextColor)
        dockAdapter?.updateTheme(tokens, lowRamPolicy.enabled)
        gridAdapter?.updateTheme(tokens, lowRamPolicy.enabled)
        refreshDashboardTelemetry()
        Toast.makeText(this, "Theme: ${next.displayName}", Toast.LENGTH_SHORT).show()
    }

    private fun launchLiveTv() {
        val intent = appRepo.findLiveTvIntent()
        if (intent != null) {
            runCatching { startActivity(intent) }.onFailure {
                Toast.makeText(this, "Unable to open Live TV activity", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "No vendor Live TV package found; use Stock Launcher from Device Centre", Toast.LENGTH_LONG).show()
        }
    }

    private fun launchApp(entry: AppEntry) {
        runCatching {
            startActivity(entry.buildLaunchIntent())
        }.onFailure {
            Toast.makeText(this, "Cannot launch ${entry.label}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAppActionsDialog(entry: AppEntry) {
        val isPinned = prefs.getPinnedPackages().contains(entry.packageName)
        val options = arrayOf(
            if (isPinned) "Unpin from Dock" else "Pin to Dock",
            "Hide from Launcher",
            "Restore Hidden Apps",
            "App Info",
            "Open Stock Launcher"
        )
        AlertDialog.Builder(this)
            .setTitle(entry.label)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        prefs.togglePinnedPackage(entry.packageName)
                        reloadApps()
                    }
                    1 -> {
                        prefs.hidePackage(entry.packageName)
                        reloadApps()
                    }
                    2 -> {
                        prefs.clearHiddenPackages()
                        reloadApps()
                    }
                    3 -> {
                        val infoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${entry.packageName}")
                        }
                        runCatching { startActivity(infoIntent) }
                    }
                    4 -> StockLauncherGuard.launchOriginalLauncher(this)
                }
            }
            .show()
    }
}
