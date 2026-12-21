package com.shibma.launcher.feature.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ShaderBackdropView
import com.shibma.launcher.core.design.ShaderTheme
import com.shibma.launcher.core.design.ThemeConfig
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvTransitions
import com.shibma.launcher.core.design.WallpaperDecoder
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Ambient Screensaver showcasing both real-life GLSL Shader Themes and Nature Scenes:
 * - Press DPAD Left/Right to cycle live shaders & nature wallpapers in real time
 * - Burn-in-safe drifting editorial clock, optional weather & Now Playing readout
 */
class ScreensaverActivity : AppCompatActivity() {

    private val sceneItems: List<Pair<ShaderTheme, WallpaperStyle>> = listOf(
        ShaderTheme.AURORA_BOREALIS to WallpaperStyle.AURORA_FOREST,
        ShaderTheme.LIQUID_CAUSTICS to WallpaperStyle.OCEAN_HORIZON,
        ShaderTheme.RAIN_GLASS to WallpaperStyle.ALPINE_TWILIGHT,
        ShaderTheme.MOLTEN_SILK to WallpaperStyle.AMBIENT_ORBS,
        ShaderTheme.COSMIC_NEBULA to WallpaperStyle.DESERT_NIGHT,
        ShaderTheme.IRIDESCENT_FILM to WallpaperStyle.DEEP_OBSIDIAN,
        ShaderTheme.SUNSET_OCEAN to WallpaperStyle.OCEAN_HORIZON,
        ShaderTheme.HEARTH_EMBERS to WallpaperStyle.DESERT_NIGHT,
        ShaderTheme.OFF to WallpaperStyle.PHOTO_ALPINE_LAKE,
        ShaderTheme.OFF to WallpaperStyle.PHOTO_REDWOOD_FOREST,
        ShaderTheme.OFF to WallpaperStyle.PHOTO_WATERFALL,
        ShaderTheme.OFF to WallpaperStyle.PHOTO_SAVANNA_DUSK,
        ShaderTheme.OFF to WallpaperStyle.PHOTO_SNOW_LEOPARD,
        ShaderTheme.OFF to WallpaperStyle.PHOTO_BENGAL_TIGER,
        ShaderTheme.OFF to WallpaperStyle.PHOTO_FOREST_STAG,
        ShaderTheme.OFF to WallpaperStyle.PHOTO_HUMPBACK_WHALE,
        ShaderTheme.OFF to WallpaperStyle.ALPINE_TWILIGHT,
        ShaderTheme.OFF to WallpaperStyle.AURORA_FOREST,
        ShaderTheme.OFF to WallpaperStyle.OCEAN_HORIZON,
        ShaderTheme.OFF to WallpaperStyle.DESERT_NIGHT
    )
    private var sceneIdx = 0
    private var customBitmap: Bitmap? = null
    private var activeStockBitmap: Bitmap? = null
    private lateinit var baseConfig: ThemeConfig
    private lateinit var prefs: ShibmaPrefs
    private var lowRam = false
    private var shaderScale = 0.45f
    private var shaderFps = 30
    private lateinit var shaderView: ShaderBackdropView
    private lateinit var backdropView: LiquidGlassBackdropView
    private lateinit var overlayView: AerialHorizonView
    private lateinit var infoCol: LinearLayout
    private lateinit var hintTextView: TextView

    private val shiftHandler = Handler(Looper.getMainLooper())
    private val burnInShift = object : Runnable {
        override fun run() {
            if (!isFinishing && ::infoCol.isInitialized) {
                infoCol.animate()
                    .translationX(Random.nextInt(-16, 17).toFloat())
                    .translationY(Random.nextInt(-12, 13).toFloat())
                    .setDuration(900L)
                    .start()
                shiftHandler.postDelayed(this, 60_000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = ShibmaPrefs(this)
        val snap = LowRamMonitor.readSnapshot(this)
        val policy = LowRamMonitor.policyForTier(snap.hardwareTier)
        lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        shaderScale = policy.shaderScale
        shaderFps = policy.shaderFpsCap
        baseConfig = prefs.getThemeConfig()

        sceneIdx = if (baseConfig.shader.theme != ShaderTheme.OFF) {
            sceneItems.indexOfFirst { it.first == baseConfig.shader.theme }.coerceAtLeast(0)
        } else {
            sceneItems.indexOfFirst { it.first == ShaderTheme.OFF && it.second == baseConfig.wallpaperStyle }.let { if (it >= 0) it else 0 }
        }
        customBitmap = if (baseConfig.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && baseConfig.shader.theme == ShaderTheme.OFF && !baseConfig.customWallpaperUri.isNullOrBlank()) {
            WallpaperDecoder.decodeSampled(this, baseConfig.customWallpaperUri!!, 1280, 720)
        } else {
            null
        }

        val tokens = ThemeEngine.resolve(baseConfig.copy(backgroundDimAlpha = 0.14f), lowRamMode = lowRam)
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val root = FrameLayout(this)
        backdropView = LiquidGlassBackdropView(this).apply { applyTheme(tokens, customBitmap, lowRam) }
        root.addView(backdropView)

        shaderView = ShaderBackdropView(this).apply {
            onShaderUnavailable = {
                backdropView.visibility = View.VISIBLE
            }
        }
        root.addView(shaderView)

        overlayView = AerialHorizonView(this, tokens, lowRam, showAuroraOverlay = false)
        root.addView(overlayView)

        infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.START
            ).apply {
                setMargins(dp(44), dp(24), dp(32), dp(36))
            }
        }
        val clockMode = prefs.getClockFormatMode()
        infoCol.addView(TextClock(this).apply {
            format12Hour = if (clockMode == "24H") "HH:mm" else "h:mm"
            format24Hour = if (clockMode == "12H") "h:mm" else "HH:mm"
            textSize = 78f
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            setShadowLayer(4f, 0f, 2f, Color.argb(120, 0, 0, 0))
        })
        infoCol.addView(TextClock(this).apply {
            format12Hour = if (clockMode == "24H") "EEEE, MMMM d" else "EEEE, MMMM d · a"
            format24Hour = if (clockMode == "12H") "EEEE, MMMM d · a" else "EEEE, MMMM d"
            textSize = 20f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.NORMAL)
            setTextColor(ColorUtils.blendARGB(Color.WHITE, tokens.accentColor, 0.25f))
            setShadowLayer(2f, 0f, 1f, Color.argb(120, 0, 0, 0))
        })
        val cachedWeather = prefs.getCachedWeatherSummary()
        if (prefs.showWeatherSection() && cachedWeather.isNotBlank()) {
            infoCol.addView(TextView(this).apply {
                val city = prefs.getWeatherCityLabel()
                text = if (city.isNotBlank()) "$city · $cachedWeather" else cachedWeather
                textSize = 15f
                setTextColor(Color.argb(230, 240, 246, 255))
                setPadding(0, dp(6), 0, 0)
            })
        }
        val np = ShibmaNowPlayingService.readCurrentMedia(this)
        if (np != null && np.title.isNotBlank()) {
            infoCol.addView(TextView(this).apply {
                text = "♪ ${np.title}${if (np.artist.isNotBlank()) " · ${np.artist}" else ""}"
                textSize = 14f
                setTextColor(Color.argb(215, 226, 232, 240))
                setPadding(0, dp(4), 0, 0)
            })
        }
        root.addView(infoCol)

        val hintPill = LiquidGlassCardView(this).apply {
            setCornerRadiusDp(22f)
            setInteractiveGlass(false)
            applyTheme(tokens, lowRam)
            setPadding(dp(18), dp(10), dp(18), dp(10))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            ).apply {
                setMargins(dp(24), dp(24), dp(42), dp(42))
            }
        }
        hintTextView = TextView(this).apply {
            textSize = 12.5f
            setTextColor(Color.WHITE)
        }
        hintPill.addView(hintTextView)
        root.addView(hintPill)

        setContentView(root)
        applyActiveScene()
        shiftHandler.postDelayed(burnInShift, 60_000L)
    }

    override fun onResume() {
        super.onResume()
        if (::shaderView.isInitialized) shaderView.onResume()
    }

    override fun onPause() {
        shiftHandler.removeCallbacks(burnInShift)
        if (::shaderView.isInitialized) shaderView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        activeStockBitmap?.recycle()
        activeStockBitmap = null
        super.onDestroy()
    }

    private fun applyActiveScene() {
        if (customBitmap != null) {
            shaderView.applyConfig(baseConfig.shader.copy(theme = ShaderTheme.OFF), shaderScale, shaderFps, 0xFF38BDF8.toInt(), 0xFFA855F7.toInt(), true, 0.16f, true)
            backdropView.visibility = View.VISIBLE
            hintTextView.text = "Ambient Mode · Any key to exit"
            return
        }
        val (shader, nature) = sceneItems[sceneIdx]
        val nextTokens = ThemeEngine.resolve(
            baseConfig.copy(wallpaperStyle = nature, backgroundDimAlpha = 0.14f),
            lowRamMode = lowRam
        )
        val prevStock = activeStockBitmap
        val nextStock = if (shader == ShaderTheme.OFF && nature.isStockPhoto) {
            WallpaperDecoder.decodeStockWallpaper(this, nature, if (lowRam) 960 else 1280, if (lowRam) 540 else 720)
        } else {
            null
        }
        activeStockBitmap = nextStock
        backdropView.applyTheme(nextTokens, nextStock, lowRam)
        if (prevStock != null && prevStock != nextStock && !prevStock.isRecycled) {
            prevStock.recycle()
        }
        if (shader != ShaderTheme.OFF) {
            shaderView.applyConfig(
                config = baseConfig.shader.copy(theme = shader),
                tierDefaultScale = shaderScale,
                tierDefaultFps = shaderFps,
                primaryAccent = shader.primaryHex,
                secondaryAccent = shader.secondaryHex,
                isDark = true,
                dimAlpha = 0.12f,
                reduceMotion = false
            )
            backdropView.visibility = View.GONE
            hintTextView.text = "Shader: ${shader.displayName} · ◀ / ▶ Switch · OK/Back to exit"
        } else {
            shaderView.applyConfig(baseConfig.shader.copy(theme = ShaderTheme.OFF), shaderScale, shaderFps, nextTokens.accentColor, nextTokens.secondaryAccentColor, true, 0.14f, true)
            backdropView.visibility = View.VISIBLE
            hintTextView.text = "Scene: ${nature.displayName} · ◀ / ▶ Switch · OK/Back to exit"
        }
    }

    private fun cycleScene(delta: Int) {
        if (customBitmap != null) {
            TvTransitions.finishSmooth(this)
            return
        }
        sceneIdx = (sceneIdx + delta + sceneItems.size) % sceneItems.size
        applyActiveScene()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> cycleScene(-1)
                KeyEvent.KEYCODE_DPAD_RIGHT -> cycleScene(+1)
                else -> TvTransitions.finishSmooth(this)
            }
        }
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            TvTransitions.finishSmooth(this)
        }
        return true
    }
}

private class AerialHorizonView(
    context: Context,
    private val tokens: ThemeTokens,
    private val lowRam: Boolean,
    private val showAuroraOverlay: Boolean
) : View(context) {

    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wavePath = Path()
    private var phase = 0.2f
    private var animator: ValueAnimator? = null

    private val starX = FloatArray(22) { ((it * 73 + 19) % 100) / 100f }
    private val starY = FloatArray(22) { ((it * 41 + 11) % 58) / 100f }
    private val starR = FloatArray(22) { 1.1f + (it % 3) * 0.6f }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!tokens.reduceMotion && tokens.animationSpeed > 0f && showAuroraOverlay) {
            animator = ValueAnimator.ofFloat(0f, (Math.PI * 2.0).toFloat()).apply {
                duration = if (lowRam) 22000L else 15000L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    phase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (!showAuroraOverlay) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        for (i in starX.indices) {
            val sx = ((starX[i] + phase * 0.012f) % 1f) * w
            val sy = starY[i] * h
            val twinkle = (0.4f + 0.6f * sin(phase + i)).coerceIn(0.2f, 1f)
            starPaint.color = Color.argb((115 * twinkle).toInt(), 255, 255, 255)
            canvas.drawCircle(sx, sy, starR[i] * resources.displayMetrics.density, starPaint)
        }

        wavePath.reset()
        wavePath.moveTo(0f, h)
        val baseY = h * 0.52f
        val amp = h * 0.055f
        for (i in 0..16) {
            val frac = i / 16f
            wavePath.lineTo(frac * w, baseY + sin(frac * 1.8f * Math.PI.toFloat() + phase) * amp)
        }
        wavePath.lineTo(w, h)
        wavePath.close()
        wavePaint.shader = LinearGradient(
            0f, baseY - amp, 0f, h,
            ColorUtils.setAlphaComponent(tokens.accentColor, 34),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(wavePath, wavePaint)
    }
}
