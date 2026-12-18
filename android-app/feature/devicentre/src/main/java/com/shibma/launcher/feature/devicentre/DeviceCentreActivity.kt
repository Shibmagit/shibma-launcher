package com.shibma.launcher.feature.devicentre

import android.content.Intent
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
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.SelfUpdateChecker
import com.shibma.launcher.core.system.ShibmaPrefs
import com.shibma.launcher.core.system.StockLauncherGuard
import com.shibma.launcher.feature.remote.InputSettingsActivity
import com.shibma.launcher.feature.store.LauncherUpdateFlow
import java.net.InetAddress
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Shibma Device Centre:
 * - Unprivileged hardware, RAM, internal + USB storage, network, ADB & input diagnostics
 * - Stock Launcher & Live TV safe recovery actions
 * - Launchers for Built-In File Manager, Phone Companion (QR) & Remote Settings
 */
class DeviceCentreActivity : AppCompatActivity() {

    private val diagExecutor = Executors.newSingleThreadExecutor()
    private lateinit var infoView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = ShibmaPrefs(this)
        val snap = LowRamMonitor.readSnapshot(this)
        val lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        val tokens = ThemeEngine.resolve(prefs.getThemeConfig(), lowRamMode = lowRam)
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val rootFrame = FrameLayout(this)
        val backdrop = LiquidGlassBackdropView(this).apply { applyTheme(tokens, lowRamMode = lowRam) }
        rootFrame.addView(backdrop)

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(26), dp(22), dp(26), dp(24))
        }

        content.addView(TextView(this).apply {
            text = "Shibma Device Centre"
            textSize = 23f
            typeface = tokens.fontTypeface
            setTextColor(tokens.primaryTextColor)
        })
        content.addView(TextView(this).apply {
            text = "Hardware telemetry, utilities & OEM stock launcher protection (unprivileged Android APIs)"
            textSize = 12.5f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(3), 0, dp(14))
        })

        infoView = TextView(this).apply {
            textSize = 13f
            setLineSpacing(dp(4).toFloat(), 1.0f)
            setTextColor(tokens.primaryTextColor)
        }
        val infoCard = LiquidGlassCardView(this).apply {
            applyTheme(tokens, lowRamMode = lowRam)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14) }
            setPadding(dp(18), dp(14), dp(18), dp(14))
            addView(infoView)
        }
        content.addView(infoCard)

        // Row 1: Stock Recovery & Live TV
        val row1 = makeRow(dp(10))
        row1.addView(buildActionCard(tokens, lowRam, "Open Stock Launcher", dp(8)) {
            if (!StockLauncherGuard.launchOriginalLauncher(this)) {
                Toast.makeText(this, "No alternate stock launcher found", Toast.LENGTH_SHORT).show()
            }
        })
        row1.addView(buildActionCard(tokens, lowRam, "Default Home App", dp(8)) {
            StockLauncherGuard.openSystemHomeChooser(this)
        })
        row1.addView(buildActionCard(tokens, lowRam, "Open Live TV", dp(8)) {
            val tv = AppDiscoveryRepository(this).findLiveTvIntent()
            if (tv != null) startActivity(tv)
            else Toast.makeText(this, "Use Stock Launcher if vendor Live TV is embedded", Toast.LENGTH_SHORT).show()
        })
        row1.addView(buildActionCard(tokens, lowRam, "System Settings", 0) {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
        content.addView(row1)

        // Row 2: Utilities & Diagnostics
        val row2 = makeRow(dp(10))
        row2.addView(buildActionCard(tokens, lowRam, "Built-in File Manager", dp(8)) {
            startActivity(Intent(this, FileManagerActivity::class.java))
        })
        row2.addView(buildActionCard(tokens, lowRam, "Phone Companion (QR)", dp(8)) {
            startActivity(Intent(this, PhoneCompanionActivity::class.java))
        })
        row2.addView(buildActionCard(tokens, lowRam, "Remote & Air Mouse", dp(8)) {
            startActivity(Intent(this, InputSettingsActivity::class.java))
        })
        row2.addView(buildActionCard(tokens, lowRam, "Run Net Diagnostics", 0) {
            runNetworkDiagnostics()
        })
        content.addView(row2)

        // Row 3: Self-Updater
        val row3 = makeRow(0)
        row3.addView(buildActionCard(tokens, lowRam, "Check for Shibma Launcher Updates (GitHub Releases)", 0) {
            LauncherUpdateFlow.checkAndPrompt(this, manual = true)
        })
        content.addView(row3)

        scroll.addView(content)
        rootFrame.addView(scroll)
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
        val usbSummary = if (telemetry.externalVolumes.isEmpty()) {
            "None mounted"
        } else {
            telemetry.externalVolumes.joinToString {
                String.format(Locale.US, "%s (%.1f/%.1f GB free)", it.label, it.freeGb, it.totalGb)
            }
        }

        infoView.text = StringBuilder().apply {
            appendLine("Device: ${telemetry.manufacturer} ${telemetry.model} (board: ${telemetry.board})")
            appendLine("OS & Firmware: Android ${telemetry.androidVersion} (API ${telemetry.sdkInt}) • ${telemetry.firmwareFingerprint}")
            appendLine("CPU: ${telemetry.cpuCores} cores • ABIs: ${telemetry.cpuAbis}")
            appendLine("Display: ${telemetry.resolutionText} @ ${telemetry.refreshRateHz} Hz")
            appendLine("Memory (RAM): ${telemetry.availableRamMb} MB free / ${telemetry.totalRamMb} MB total (Heap ${snap.appHeapUsedMb}/${snap.appHeapMaxMb} MB)")
            appendLine("Low RAM Protection: ${if (snap.lowRamRecommended) "Recommended / Active" else "Standard Mode"}")
            appendLine(String.format(Locale.US, "Internal Storage: %.2f GB free / %.2f GB total", telemetry.storageFreeGb, telemetry.storageTotalGb))
            appendLine("External / USB Volumes: $usbSummary")
            appendLine("Network: ${telemetry.networkSummary} • Local IP: ${telemetry.localIpAddress} • Uptime: ${telemetry.uptimeMinutes} min")
            appendLine("ADB Debugging Setting: ${if (telemetry.adbDebuggingEnabled) "ON" else "OFF"} (Standard read)")
            val appVer = SelfUpdateChecker.getInstalledVersionName(this@DeviceCentreActivity)
            val certFp = SelfUpdateChecker.installedSigningCertSha256(this@DeviceCentreActivity)?.take(20) ?: "?"
            appendLine("Shibma Build: v$appVer • Signing Cert SHA-256: $certFp…")
            appendLine("OEM / Alternate Home Apps: ${otherHomes.joinToString { "${it.label} (${it.packageName})" }.ifBlank { "None" }}")
            appendLine("Input Devices: ${telemetry.inputDevices.joinToString(", ").ifBlank { "Virtual / Default" }}")
            if (netDiagNote != null) append("\nDiagnostics: $netDiagNote")
        }.toString()
    }

    private fun runNetworkDiagnostics() {
        Toast.makeText(this, "Testing DNS & Internet connectivity…", Toast.LENGTH_SHORT).show()
        diagExecutor.execute {
            val start = System.currentTimeMillis()
            val ok = runCatching { InetAddress.getByName("github.com").hostAddress }.getOrNull()
            val ms = System.currentTimeMillis() - start
            val note = if (ok != null) "DNS resolved github.com -> $ok in ${ms}ms" else "DNS check offline / unreachable"
            runOnUiThread { populateTelemetry(note) }
        }
    }

    private fun makeRow(bottomPx: Int): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = bottomPx }
    }

    private fun buildActionCard(
        tokens: ThemeTokens,
        lowRam: Boolean,
        label: String,
        marginEndPx: Int,
        onClick: () -> Unit
    ): LiquidGlassCardView {
        val d = resources.displayMetrics.density
        return LiquidGlassCardView(this).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(12f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = marginEndPx
            }
            val p = (12 * d).toInt()
            setPadding(p, p, p, p)
            setOnClickListener { onClick() }
            addView(TextView(context).apply {
                text = label
                textSize = 12.5f
                typeface = tokens.fontTypeface
                setTextColor(tokens.accentColor)
            })
        }
    }
}
