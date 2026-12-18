package com.shibma.launcher.feature.devicentre

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemePreset
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.StockLauncherGuard
import java.util.Locale

/**
 * Shibma Device Centre: hardware telemetry (RAM, Storage, CPU, Display, Network)
 * and safe OEM Stock Launcher / Default Home recovery controls.
 */
class DeviceCentreActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val telemetry = DeviceInfoProvider.collect(this)
        val snap = LowRamMonitor.readSnapshot(this)
        val tokens = ThemeEngine.resolve(
            preset = ThemePreset.SHIBMA_LIQUID_GLASS,
            isDark = true,
            lowRamMode = snap.lowRamRecommended
        )

        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = ScrollView(this).apply {
            setBackgroundColor(tokens.backgroundColor)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(24), dp(28), dp(24))
        }

        content.addView(TextView(this).apply {
            text = "Shibma Device Centre"
            textSize = 22f
            setTextColor(tokens.primaryTextColor)
        })
        content.addView(TextView(this).apply {
            text = "Standard unprivileged telemetry & OEM recovery controls"
            textSize = 13f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(4), 0, dp(16))
        })

        val statsText = StringBuilder().apply {
            appendLine("Device: ${telemetry.manufacturer} ${telemetry.model} (board: ${telemetry.board})")
            appendLine("Android: ${telemetry.androidVersion} (API ${telemetry.sdkInt}) • ABIs: ${telemetry.cpuAbis}")
            appendLine("Display: ${telemetry.resolutionText} @ ${telemetry.refreshRateHz} Hz")
            appendLine("RAM: ${telemetry.availableRamMb} MB free / ${telemetry.totalRamMb} MB total (Heap ${snap.appHeapUsedMb}/${snap.appHeapMaxMb} MB)")
            appendLine("Low RAM Mode Recommended: ${if (snap.lowRamRecommended) "YES (1 GB Optimization Active)" else "NO"}")
            appendLine(
                String.format(
                    Locale.US,
                    "Internal Storage: %.2f GB free / %.2f GB total",
                    telemetry.storageFreeGb,
                    telemetry.storageTotalGb
                )
            )
            appendLine("Network: ${telemetry.networkSummary} • Uptime: ${telemetry.uptimeMinutes} min")
            val otherHomes = StockLauncherGuard.findOtherHomeLaunchers(this@DeviceCentreActivity)
            append("Detected OEM / Other Launchers: ${otherHomes.joinToString { it.packageName }.ifBlank { "None" }}")
        }.toString()

        val infoCard = LiquidGlassCardView(this).apply {
            applyTheme(tokens, lowRamMode = snap.lowRamRecommended)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
            setPadding(dp(18), dp(16), dp(18), dp(16))
            addView(TextView(this@DeviceCentreActivity).apply {
                text = statsText
                textSize = 13.5f
                setLineSpacing(dp(4).toFloat(), 1.0f)
                setTextColor(tokens.primaryTextColor)
            })
        }
        content.addView(infoCard)

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        actionsRow.addView(buildActionCard(tokens, snap.lowRamRecommended, "Open Stock Launcher", dp(8)) {
            if (!StockLauncherGuard.launchOriginalLauncher(this)) {
                Toast.makeText(this, "No alternate stock launcher found", Toast.LENGTH_SHORT).show()
            }
        })
        actionsRow.addView(buildActionCard(tokens, snap.lowRamRecommended, "Default Home App", dp(8)) {
            StockLauncherGuard.openSystemHomeChooser(this)
        })
        actionsRow.addView(buildActionCard(tokens, snap.lowRamRecommended, "System Settings", 0) {
            runCatching {
                startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        })

        content.addView(actionsRow)
        root.addView(content)
        setContentView(root)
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
            setCornerRadiusDp(14f)
            applyTheme(tokens, lowRamMode = lowRam)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = marginEndPx
            }
            val pH = (14 * d).toInt()
            val pV = (14 * d).toInt()
            setPadding(pH, pV, pH, pV)
            setOnClickListener { onClick() }
            addView(TextView(context).apply {
                text = label
                textSize = 13.5f
                setTextColor(tokens.accentColor)
            })
        }
    }
}
