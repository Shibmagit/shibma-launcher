package com.shibma.launcher.feature.home

import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.ShaderBackdropView
import com.shibma.launcher.core.design.ShaderTheme
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.WallpaperDecoder
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs
import kotlin.random.Random

/**
 * Official Android TV system DreamService screensaver selectable in TV Settings -> Screen saver.
 * Reuses the active live GLSL shader theme (or nature backdrop) with burn-in-safe drifting clock.
 */
class ShibmaDreamService : DreamService() {

    private var shaderView: ShaderBackdropView? = null
    private var infoCol: LinearLayout? = null
    private val shiftHandler = Handler(Looper.getMainLooper())
    private val burnInShift = object : Runnable {
        override fun run() {
            val col = infoCol ?: return
            val dx = (Random.nextInt(-18, 19)).toFloat()
            val dy = (Random.nextInt(-14, 15)).toFloat()
            col.animate().translationX(dx).translationY(dy).setDuration(900L).start()
            shiftHandler.postDelayed(this, 60_000L)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false

        val prefs = ShibmaPrefs(this)
        val snap = LowRamMonitor.readSnapshot(this)
        val policy = LowRamMonitor.policyForTier(snap.hardwareTier)
        val cfg = prefs.getThemeConfig()
        val lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        val tokens = ThemeEngine.resolve(cfg, lowRamMode = lowRam)

        val wp = if (cfg.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && !cfg.customWallpaperUri.isNullOrBlank()) {
            WallpaperDecoder.decodeSampled(this, cfg.customWallpaperUri!!, 1280, 720)
        } else {
            null
        }

        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val root = FrameLayout(this)
        val fallbackBackdrop = LiquidGlassBackdropView(this).apply {
            applyTheme(tokens.copy(backgroundDimAlpha = 0.16f), wp, lowRam)
        }
        root.addView(fallbackBackdrop)

        val effectiveShader = if (cfg.shader.theme != ShaderTheme.OFF) cfg.shader
        else cfg.shader.copy(theme = ShaderTheme.AURORA_BOREALIS)

        val sv = ShaderBackdropView(this).apply {
            applyConfig(
                config = effectiveShader,
                tierDefaultScale = policy.shaderScale,
                tierDefaultFps = policy.shaderFpsCap,
                primaryAccent = tokens.accentColor,
                secondaryAccent = tokens.secondaryAccentColor,
                isDark = true,
                dimAlpha = 0.12f,
                reduceMotion = lowRam && cfg.reduceMotion
            )
        }
        shaderView = sv
        root.addView(sv)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.START
            ).apply { setMargins(dp(44), dp(24), dp(32), dp(38)) }
        }
        val mode = prefs.getClockFormatMode()
        col.addView(TextClock(this).apply {
            format12Hour = if (mode == "24H") "HH:mm" else "h:mm"
            format24Hour = if (mode == "12H") "h:mm" else "HH:mm"
            textSize = 72f
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            setShadowLayer(8f, 0f, 2f, Color.argb(120, 0, 0, 0))
        })
        col.addView(TextClock(this).apply {
            format12Hour = "EEEE, d MMMM"
            format24Hour = "EEEE, d MMMM"
            textSize = 18f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setTextColor(Color.argb(225, 241, 245, 249))
        })
        val weather = prefs.getCachedWeatherSummary()
        if (prefs.showWeatherSection() && weather.isNotBlank()) {
            col.addView(TextView(this).apply {
                text = "${prefs.getWeatherCityLabel().ifBlank { "Weather" }} · $weather"
                textSize = 14f
                setTextColor(tokens.accentColor)
                setPadding(0, dp(4), 0, 0)
            })
        }
        val np = ShibmaNowPlayingService.readCurrentMedia(this)
        if (np != null && np.title.isNotBlank()) {
            col.addView(TextView(this).apply {
                text = "♪ ${np.title}${if (np.artist.isNotBlank()) " · ${np.artist}" else ""}"
                textSize = 13.5f
                setTextColor(Color.argb(200, 226, 232, 240))
                setPadding(0, dp(4), 0, 0)
            })
        }
        infoCol = col
        root.addView(col)
        setContentView(root)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        shaderView?.onResume()
        shiftHandler.postDelayed(burnInShift, 60_000L)
    }

    override fun onDreamingStopped() {
        shiftHandler.removeCallbacks(burnInShift)
        shaderView?.onPause()
        super.onDreamingStopped()
    }
}
