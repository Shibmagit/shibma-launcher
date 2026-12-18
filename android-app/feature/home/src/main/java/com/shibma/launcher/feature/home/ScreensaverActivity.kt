package com.shibma.launcher.feature.home

import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.WallpaperDecoder
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs

/**
 * Lightweight Screensaver & Ambient Mode:
 * Shows clock, date & Liquid Glass ambient horizon or user wallpaper; exits immediately on any key/tap.
 */
class ScreensaverActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = ShibmaPrefs(this)
        val snap = LowRamMonitor.readSnapshot(this)
        val lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        val cfg = prefs.getThemeConfig()
        val wp = if (cfg.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && !cfg.customWallpaperUri.isNullOrBlank()) {
            WallpaperDecoder.decodeSampled(this, cfg.customWallpaperUri!!, 1280, 720)
        } else {
            null
        }
        val tokens = ThemeEngine.resolve(cfg, lowRamMode = lowRam)
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val root = FrameLayout(this)
        root.addView(LiquidGlassBackdropView(this).apply { applyTheme(tokens, wp, lowRam) })

        val card = LiquidGlassCardView(this).apply {
            setCornerRadiusDp(28f)
            applyTheme(tokens, lowRam)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            setPadding(dp(44), dp(28), dp(44), dp(28))
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        col.addView(TextClock(this).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            textSize = 68f
            typeface = tokens.fontTypeface
            setTextColor(tokens.primaryTextColor)
        })
        col.addView(TextClock(this).apply {
            format12Hour = "EEEE, MMMM d"
            format24Hour = "EEEE, MMMM d"
            textSize = 20f
            typeface = tokens.fontTypeface
            setTextColor(tokens.accentColor)
        })
        col.addView(TextView(this).apply {
            text = "Shibma Ambient Mode · Press any key to return"
            textSize = 12f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(12), 0, 0)
        })

        card.addView(col)
        root.addView(card)
        setContentView(root)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP) {
            finish()
        }
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            finish()
        }
        return true
    }
}
