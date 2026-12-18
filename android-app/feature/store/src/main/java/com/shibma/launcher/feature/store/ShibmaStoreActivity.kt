package com.shibma.launcher.feature.store

import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemePreset
import com.shibma.launcher.core.system.LowRamMonitor

/**
 * Phase 4 modular starter entry point for Shibma Store.
 * Stays completely unloaded from RAM until explicitly opened by the user.
 */
class ShibmaStoreActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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

        val header = TextView(this).apply {
            text = "Shibma Store (Modular Starter)"
            textSize = 22f
            setTextColor(tokens.primaryTextColor)
        }
        val subtitle = TextView(this).apply {
            text = "Android TV compatibility filtering, SHA/signature verification & USB/QR APK install (Phase 4)"
            textSize = 13f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(4), 0, dp(16))
        }
        content.addView(header)
        content.addView(subtitle)

        ShibmaStoreCatalogue.SAMPLE_APPS.forEach { listing ->
            val compatible = listing.isCompatibleWithDevice()
            val card = LiquidGlassCardView(this).apply {
                isFocusable = true
                applyTheme(tokens, lowRamMode = snap.lowRamRecommended)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(12) }
                layoutParams = lp
                setPadding(dp(18), dp(14), dp(18), dp(14))
            }

            val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val titleView = TextView(this).apply {
                text = "${listing.name}  •  ${listing.versionName}  •  ${listing.sizeMb} MB"
                textSize = 15f
                setTextColor(tokens.primaryTextColor)
            }
            val metaView = TextView(this).apply {
                text = "${listing.category.title} · ${listing.sourceLabel} · " +
                    if (compatible) "Compatible with this TV box" else "Requires newer SDK"
                textSize = 12f
                setTextColor(tokens.accentColor)
                setPadding(0, dp(4), 0, dp(4))
            }
            val descView = TextView(this).apply {
                text = listing.summary
                textSize = 12f
                setTextColor(tokens.secondaryTextColor)
            }
            row.addView(titleView)
            row.addView(metaView)
            row.addView(descView)
            card.addView(row)
            content.addView(card)
        }

        root.addView(content)
        setContentView(root)
    }
}
