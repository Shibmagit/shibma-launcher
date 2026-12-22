package com.shibma.launcher.feature.devicentre

import android.content.Intent
import android.graphics.Typeface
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
import com.shibma.launcher.core.design.TvGlassUi
import com.shibma.launcher.core.design.TvIconKind
import com.shibma.launcher.core.system.AppDiscoveryRepository
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.SelfUpdateChecker
import com.shibma.launcher.core.system.ShibmaPrefs
import com.shibma.launcher.core.system.StockLauncherGuard
import com.shibma.launcher.feature.remote.InputSettingsActivity
import com.shibma.launcher.core.system.LauncherUpdateFlow
import java.net.InetAddress
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Shibma Device Centre (Two-Pane Glass Telemetry + OEM Recovery & Tools):
 * - Live hardware, RAM, USB storage, IPv4, ADB flag, input devices & release cert info
 * - Direct launchers for Stock OEM Launcher, Home Chooser, Live TV, File Manager, Phone Companion & Updates
 */
class DeviceCentreActivity : AppCompatActivity() {

    private val diagExecutor = Executors.newSingleThreadExecutor()
    private lateinit var tokens: ThemeTokens
    private var lowRam = false
    private lateinit var infoView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = ShibmaPrefs(this)
        val snap = LowRamMonitor.readSnapshot(this)
        lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        tokens = ThemeEngine.resolve(prefs.getThemeConfig(), lowRamMode = lowRam)
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val rootFrame = FrameLayout(this)
        rootFrame.addView(LiquidGlassBackdropView(this).apply { applyTheme(tokens, lowRamMode = lowRam) })

        val mainSplit = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(26), dp(22), dp(26), dp(20))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }

        // Left Pane: Hardware & Signing Telemetry Card
        val leftCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.15f).apply {
                marginEnd = dp(18)
            }
        }
        leftCol.addView(TextView(this).apply {
            text = "Shibma Device Centre"
            textSize = 24f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
        })
        leftCol.addView(TextView(this).apply {
            text = "Hardware telemetry & unprivileged diagnostics"
            textSize = 12.5f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(2), 0, dp(12))
        })

        val infoScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val infoCard = LiquidGlassCardView(this).apply {
            setCornerRadiusDp(20f)
            applyTheme(tokens, lowRamMode = lowRam)
            setAlwaysHighlightGlass(true)
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }
        infoView = TextView(this).apply {
            textSize = 13f
            setLineSpacing(dp(4).toFloat(), 1.0f)
            setTextColor(tokens.primaryTextColor)
        }
        infoCard.addView(infoView)
        infoScroll.addView(infoCard)
        leftCol.addView(infoScroll)
        mainSplit.addView(leftCol)

        // Right Pane: Quick Utilities & OEM Recovery Actions
        val rightScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.9f)
        }
        val actionsCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        actionsCol.addView(TvGlassUi.makeActionRowCard(this, "Check Shibma Updates", "Query GitHub Releases & verify signature", TvIconKind.UPDATE, true, tokens, lowRam) {
            LauncherUpdateFlow.checkAndPrompt(this, manual = true)
        })
        actionsCol.addView(TvGlassUi.makeActionRowCard(this, "Open Built-in File Manager", "Browse Internal & USB drives, set wallpapers & APKs", TvIconKind.FILE_MANAGER, false, tokens, lowRam) {
            startActivity(Intent(this, FileManagerActivity::class.java))
        })
        actionsCol.addView(TvGlassUi.makeActionRowCard(this, "Phone Companion (QR Transfer)", "Send APKs, wallpapers & backups over Wi-Fi", TvIconKind.PHONE_QR, false, tokens, lowRam) {
            startActivity(Intent(this, PhoneCompanionActivity::class.java))
        })
        actionsCol.addView(TvGlassUi.makeActionRowCard(this, "Remote & Air Mouse Settings", "Prism cursor, HID devices & Universal / CARO UDP bridge", TvIconKind.REMOTE, false, tokens, lowRam) {
            startActivity(Intent(this, InputSettingsActivity::class.java))
        })
        actionsCol.addView(TvGlassUi.makeActionRowCard(this, "Run Network & DNS Test", "Measures DNS lookup reachability", TvIconKind.WIFI, false, tokens, lowRam) {
            runNetworkDiagnostics()
        })
        actionsCol.addView(TvGlassUi.makeActionRowCard(this, "Open Live TV", "Uses preferred Live TV override or auto-discovers OEM TV", TvIconKind.LIVE_TV, false, tokens, lowRam) {
            val tv = AppDiscoveryRepository(this).findLiveTvIntent(ShibmaPrefs(this).getPreferredLiveTvPackage())
            if (tv != null) startActivity(tv)
            else Toast.makeText(this, "No Live TV app found — choose an override in Studio → Universal TV", Toast.LENGTH_SHORT).show()
        })
        actionsCol.addView(TvGlassUi.makeActionRowCard(this, "Default Home App Guide (${telemetryManufacturer()})", StockLauncherGuard.getOemHomeGuidance(telemetryManufacturer()), TvIconKind.STOCK_HOME, false, tokens, lowRam) {
            StockLauncherGuard.openSystemHomeChooser(this)
        })
        actionsCol.addView(TvGlassUi.makeActionRowCard(this, "Open Stock OEM Launcher", "Preserved intact — switch anytime", TvIconKind.STOCK_HOME, false, tokens, lowRam) {
            if (!StockLauncherGuard.launchOriginalLauncher(this)) {
                Toast.makeText(this, "No alternate stock launcher found", Toast.LENGTH_SHORT).show()
            }
        })
        actionsCol.addView(TvGlassUi.makeActionRowCard(this, "Default Home App Chooser", "Restore stock launcher as Android Home", TvIconKind.STOCK_HOME, false, tokens, lowRam) {
            StockLauncherGuard.openSystemHomeChooser(this)
        })
        actionsCol.addView(TvGlassUi.makeActionRowCard(this, "Android System Settings", "Open OS Display, Sound, Network & Developer prefs", TvIconKind.QUICK_SETTINGS, false, tokens, lowRam) {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })

        rightScroll.addView(actionsCol)
        mainSplit.addView(rightScroll)
        rootFrame.addView(mainSplit)
        TvGlassUi.attachFocusOverlay(rootFrame, tokens, prefs.isFocusGlideEnabled())
        setContentView(rootFrame)

        populateTelemetry()
    }

    override fun onDestroy() {
        diagExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun populateTelemetry(netDiagNote: String? = null) {
        val telemetry = DeviceInfoProvider.collect(this)
        val snap = LowRamMonitor.readSnapshot(this)
        val otherHomes = StockLauncherGuard.findOtherHomeLaunchers(this)
        val usbSummary = if (telemetry.externalVolumes.isEmpty()) "None mounted"
        else telemetry.externalVolumes.joinToString { String.format(Locale.US, "%s (%.1f/%.1f GB)", it.label, it.freeGb, it.totalGb) }

        val appVer = SelfUpdateChecker.getInstalledVersionName(this)
        val certFp = SelfUpdateChecker.installedSigningCertSha256(this)?.take(24) ?: "?"
        val tvInputs = runCatching { AppDiscoveryRepository(this).discoverTvInputs() }.getOrDefault(emptyList())

        infoView.text = StringBuilder().apply {
            appendLine("Device: ${telemetry.manufacturer} ${telemetry.model} (board: ${telemetry.board})")
            appendLine("Android: ${telemetry.androidVersion} (API ${telemetry.sdkInt}) • ${telemetry.firmwareFingerprint}")
            appendLine("Hardware Tier: ${snap.hardwareTier.displayName}")
            appendLine("CPU: ${telemetry.cpuCores} cores • ABIs: ${telemetry.cpuAbis}")
            appendLine("Display: ${telemetry.resolutionText} @ ${telemetry.refreshRateHz} Hz")
            appendLine("RAM: ${telemetry.availableRamMb} MB free / ${telemetry.totalRamMb} MB total (Heap ${snap.appHeapUsedMb}/${snap.appHeapMaxMb} MB)")
            appendLine("TV / HDMI Inputs: ${tvInputs.size}${if (tvInputs.isNotEmpty()) " (${tvInputs.take(4).joinToString { it.label }})" else ""}")
            appendLine(String.format(Locale.US, "Internal Storage: %.2f GB free / %.2f GB total", telemetry.storageFreeGb, telemetry.storageTotalGb))
            appendLine("USB Volumes: $usbSummary")
            val ipText = if (ShibmaPrefs(this@DeviceCentreActivity).isHideIpEnabled()) "Hidden" else telemetry.localIpAddress
            appendLine("Network: ${telemetry.networkSummary} • IP: $ipText • Up ${telemetry.uptimeMinutes}m")
            appendLine("ADB Debugging: ${if (telemetry.adbDebuggingEnabled) "ON" else "OFF"} (Standard read)")
            appendLine("Shibma Build: v$appVer • Cert SHA-256: $certFp…")
            appendLine("OEM Launchers: ${otherHomes.joinToString { it.packageName }.ifBlank { "None" }}")
            appendLine("Inputs: ${telemetry.inputDevices.joinToString(", ").ifBlank { "TV Remote" }}")
            if (netDiagNote != null) append("\nDiagnostics: $netDiagNote")
        }.toString()
    }

    private fun telemetryManufacturer(): String = android.os.Build.MANUFACTURER.ifBlank { "TV" }

    private fun runNetworkDiagnostics() {
        Toast.makeText(this, "Testing DNS & reachability…", Toast.LENGTH_SHORT).show()
        diagExecutor.execute {
            val start = System.currentTimeMillis()
            val ok = runCatching { InetAddress.getByName("github.com").hostAddress }.getOrNull()
            val ms = System.currentTimeMillis() - start
            val note = if (ok != null) "DNS resolved github.com -> $ok (${ms}ms)" else "Offline or DNS unreachable"
            runOnUiThread { populateTelemetry(note) }
        }
    }
}
