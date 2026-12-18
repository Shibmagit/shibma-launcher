package com.shibma.launcher.feature.home

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.system.AppDiscoveryRepository
import com.shibma.launcher.core.system.AppEntry
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs
import java.util.Locale

/**
 * Full Application Manager:
 * - Shows installed user & system applications (hidden apps visible too for restoring)
 * - Displays version, APK storage usage & TV compatibility status
 * - Strictly protects system packages against accidental uninstallation
 */
class AppManagerActivity : AppCompatActivity() {

    private lateinit var prefs: ShibmaPrefs
    private lateinit var appRepo: AppDiscoveryRepository
    private lateinit var tokens: ThemeTokens
    private var lowRam = false
    private lateinit var listCol: LinearLayout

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

        val mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(26), dp(20), dp(26), dp(20))
        }
        mainCol.addView(TextView(this).apply {
            text = "Application Manager"
            textSize = 22f
            typeface = tokens.fontTypeface
            setTextColor(tokens.primaryTextColor)
        })
        mainCol.addView(TextView(this).apply {
            text = "Manage installed apps, favourites, hidden apps, app settings & safe user uninstalls (System apps protected)"
            textSize = 12.5f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(3), 0, dp(12))
        })

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listCol)
        mainCol.addView(scroll)

        root.addView(mainCol)
        setContentView(root)
        refreshApps()
    }

    override fun onResume() {
        super.onResume()
        refreshApps()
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
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        listCol.removeAllViews()

        val hidden = prefs.getHiddenPackages()
        val pinned = prefs.getPinnedPackages()
        val locked = prefs.getLockedPackages()

        apps.forEach { app ->
            val flags = buildList {
                if (app.isSystemApp) add("System Protected") else add("User App")
                if (app.isTvLeanback) add("Android TV")
                if (app.packageName in pinned) add("★ Dock")
                if (app.packageName in hidden) add("Hidden")
                if (app.packageName in locked) add("PIN Locked")
            }.joinToString(" · ")

            val card = LiquidGlassCardView(this).apply {
                isFocusable = true
                isClickable = true
                setCornerRadiusDp(14f)
                applyTheme(tokens, lowRam)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
                setPadding(dp(16), dp(12), dp(16), dp(12))
                setOnClickListener { showManageDialog(app, app.packageName in hidden, app.packageName in pinned, app.packageName in locked) }
            }
            val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            row.addView(TextView(this).apply {
                text = "${app.label}  •  v${app.versionName.ifBlank { "?" }}  •  ${String.format(Locale.US, "%.1f MB", app.apkSizeMb)}"
                textSize = 14.5f
                typeface = tokens.fontTypeface
                setTextColor(tokens.primaryTextColor)
            })
            row.addView(TextView(this).apply {
                text = "${app.packageName} · $flags"
                textSize = 12f
                setTextColor(if (app.isSystemApp) tokens.secondaryTextColor else tokens.accentColor)
            })
            card.addView(row)
            listCol.addView(card)
        }
    }

    private fun showManageDialog(app: AppEntry, isHidden: Boolean, isPinned: Boolean, isLocked: Boolean) {
        val actions = ArrayList<String>().apply {
            add("Launch Application")
            add(if (isPinned) "Remove from Dock" else "Pin to Dock")
            add(if (isHidden) "Restore (Show on Home)" else "Hide from Home")
            add(if (isLocked) "Unlock Parental PIN" else "Require Parental PIN")
            add("Open App Settings & Cache")
            if (!app.isSystemApp) add("Uninstall User Application")
        }

        AlertDialog.Builder(this)
            .setTitle(app.label)
            .setItems(actions.toTypedArray()) { _, which ->
                when (actions[which]) {
                    "Launch Application" -> runCatching {
                        prefs.recordAppLaunched(app.packageName)
                        startActivity(app.buildLaunchIntent())
                    }
                    "Remove from Dock", "Pin to Dock" -> {
                        prefs.togglePinnedPackage(app.packageName)
                        refreshApps()
                    }
                    "Restore (Show on Home)" -> {
                        prefs.unhidePackage(app.packageName)
                        refreshApps()
                    }
                    "Hide from Home" -> {
                        prefs.hidePackage(app.packageName)
                        refreshApps()
                    }
                    "Unlock Parental PIN", "Require Parental PIN" -> {
                        prefs.toggleLockedPackage(app.packageName)
                        refreshApps()
                    }
                    "Open App Settings & Cache" -> runCatching {
                        startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${app.packageName}")
                            }
                        )
                    }
                    "Uninstall User Application" -> runCatching {
                        startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")))
                    }.onFailure {
                        Toast.makeText(this, "Cannot launch uninstaller", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }
}
