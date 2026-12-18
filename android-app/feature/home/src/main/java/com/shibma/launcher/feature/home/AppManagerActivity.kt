package com.shibma.launcher.feature.home

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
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
import com.shibma.launcher.core.system.AppDiscoveryRepository
import com.shibma.launcher.core.system.AppEntry
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs
import java.util.Locale

/**
 * Glass Application Manager:
 * - Installed user & system applications (hidden apps visible to restore)
 * - Displays version, APK storage usage & TV compatibility flags
 * - Strictly protects system packages against accidental uninstallation
 */
class AppManagerActivity : AppCompatActivity() {

    private lateinit var prefs: ShibmaPrefs
    private lateinit var appRepo: AppDiscoveryRepository
    private lateinit var tokens: ThemeTokens
    private var lowRam = false

    private lateinit var mainCol: LinearLayout
    private lateinit var listCol: LinearLayout
    private lateinit var drawerHost: GlassSideDrawerHost

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ShibmaPrefs(this)
        appRepo = AppDiscoveryRepository(this)
        val snap = LowRamMonitor.readSnapshot(this)
        lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        tokens = ThemeEngine.resolve(prefs.getThemeConfig(), lowRamMode = lowRam)
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val root = FrameLayout(this)
        root.addView(LiquidGlassBackdropView(this).apply { applyTheme(tokens, lowRamMode = lowRam) })

        mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(22), dp(28), dp(20))
        }
        mainCol.addView(TextView(this).apply {
            text = "Application Manager"
            textSize = 24f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
        })
        mainCol.addView(TextView(this).apply {
            text = "Manage installed apps, favourites, hidden apps, app info & protected uninstalls"
            textSize = 12.5f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(3), 0, dp(14))
        })

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listCol)
        mainCol.addView(scroll)

        root.addView(mainCol)
        drawerHost = GlassSideDrawerHost(root, mainCol)
        TvGlassUi.attachFocusOverlay(root, tokens, prefs.isFocusGlideEnabled())
        setContentView(root)
        refreshApps()
    }

    override fun onResume() {
        super.onResume()
        refreshApps()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP && event.keyCode == KeyEvent.KEYCODE_BACK && drawerHost.isOpen()) {
            drawerHost.dismiss()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun refreshApps() {
        appRepo.loadInstalledAppsAsync(
            hiddenPackages = prefs.getHiddenPackages(),
            customLabels = prefs.getCustomLabels(),
            includeHidden = true
        ) { apps ->
            runOnUiThread { renderApps(apps) }
        }
    }

    private fun renderApps(apps: List<AppEntry>) {
        listCol.removeAllViews()
        val hidden = prefs.getHiddenPackages()
        val pinned = prefs.getPinnedPackages()
        val locked = prefs.getLockedPackages()

        apps.forEach { app ->
            val flags = buildList {
                if (app.isSystemApp) add("System Protected") else add("User App")
                if (app.isTvLeanback) add("TV Banner Ready")
                if (app.packageName in pinned) add("★ Favourites")
                if (app.packageName in hidden) add("Hidden")
                if (app.packageName in locked) add("PIN Locked")
            }.joinToString(" · ")

            val card = TvGlassUi.makeActionRowCard(
                context = this,
                title = "${app.label}  •  v${app.versionName.ifBlank { "?" }}  •  ${String.format(Locale.US, "%.1f MB", app.apkSizeMb)}",
                subtitle = "${app.packageName} · $flags",
                iconKind = if (app.packageName in locked) TvIconKind.LOCK else TvIconKind.APPS_GRID,
                selected = app.packageName in pinned,
                tokens = tokens,
                lowRam = lowRam
            ) {
                showManageDrawer(app, app.packageName in hidden, app.packageName in pinned, app.packageName in locked)
            }
            listCol.addView(card)
        }
    }

    private fun showManageDrawer(app: AppEntry, isHidden: Boolean, isPinned: Boolean, isLocked: Boolean) {
        val items = arrayListOf(
            DrawerActionItem("Launch Application", app.packageName, TvIconKind.LIVE_TV) {
                prefs.recordAppLaunched(app.packageName)
                runCatching { startActivity(app.buildLaunchIntent()) }
            },
            DrawerActionItem(if (isPinned) "Remove from Favourites" else "Pin to Favourites Dock", "", TvIconKind.STAR, selected = isPinned) {
                prefs.togglePinnedPackage(app.packageName)
                refreshApps()
            },
            DrawerActionItem(if (isHidden) "Restore (Show on Home)" else "Hide from Home", "", TvIconKind.CHECK, selected = isHidden) {
                if (isHidden) prefs.unhidePackage(app.packageName) else prefs.hidePackage(app.packageName)
                refreshApps()
            },
            DrawerActionItem(if (isLocked) "Unlock Parental PIN" else "Require Parental PIN", "", TvIconKind.LOCK, selected = isLocked) {
                prefs.toggleLockedPackage(app.packageName)
                refreshApps()
            },
            DrawerActionItem("Open App Settings & Cache", "View permissions & storage in Android", TvIconKind.DEVICE) {
                runCatching {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.parse("package:${app.packageName}")))
                }
            }
        )
        if (!app.isSystemApp) {
            items.add(
                DrawerActionItem("Uninstall User Application", "Protected system apps cannot be removed", TvIconKind.UPDATE, destructive = true) {
                    runCatching {
                        startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")))
                    }.onFailure {
                        Toast.makeText(this, "Cannot launch uninstaller", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
        drawerHost.showDrawer(app.label, "${app.packageName} · v${app.versionName.ifBlank { "?" }}", tokens, lowRam, items)
    }
}
