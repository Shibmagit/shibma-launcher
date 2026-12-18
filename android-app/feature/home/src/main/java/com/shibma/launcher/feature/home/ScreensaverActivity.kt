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
import com.shibma.launcher.core.design.ThemeConfig
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvTransitions
import com.shibma.launcher.core.design.WallpaperDecoder
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs
import kotlin.math.sin

/**
 * Apple TV Aerial Nature & Ambient Screensaver:
 * - Showcases inbuilt high-detail scenic nature wallpapers (Alpine Peaks, Northern Lights,
 *   Pacific Horizon, Canyon Stars) or user wallpaper with subtle starlight motes
 * - Press DPAD Left/Right to cycle nature scenes live; any other key returns smoothly to Home
 */
class ScreensaverActivity : AppCompatActivity() {

    private val natureScenes = listOf(
        WallpaperStyle.ALPINE_TWILIGHT,
        WallpaperStyle.AURORA_FOREST,
        WallpaperStyle.OCEAN_HORIZON,
        WallpaperStyle.DESERT_NIGHT
    )
    private var sceneIdx = 0
    private var customBitmap: Bitmap? = null
    private lateinit var baseConfig: ThemeConfig
    private var lowRam = false
    private lateinit var backdropView: LiquidGlassBackdropView
    private lateinit var hintTextView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = ShibmaPrefs(this)
        val snap = LowRamMonitor.readSnapshot(this)
        lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        baseConfig = prefs.getThemeConfig()

        sceneIdx = natureScenes.indexOf(baseConfig.wallpaperStyle).let { if (it >= 0) it else 0 }
        customBitmap = if (baseConfig.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && !baseConfig.customWallpaperUri.isNullOrBlank()) {
            WallpaperDecoder.decodeSampled(this, baseConfig.customWallpaperUri!!, 1280, 720)
        } else {
            null
        }
        val activeStyle = if (customBitmap != null) WallpaperStyle.CUSTOM_IMAGE else natureScenes[sceneIdx]
        val tokens = ThemeEngine.resolve(
            baseConfig.copy(wallpaperStyle = activeStyle, backgroundDimAlpha = 0.16f),
            lowRamMode = lowRam
        )

        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val root = FrameLayout(this)
        backdropView = LiquidGlassBackdropView(this).apply { applyTheme(tokens, customBitmap, lowRam) }
        root.addView(backdropView)
        root.addView(AerialHorizonView(this, tokens, lowRam, showAuroraOverlay = customBitmap == null))

        // Crisp bottom-left Apple TV editorial typography
        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.START
            ).apply {
                setMargins(dp(44), dp(24), dp(32), dp(36))
            }
        }
        infoCol.addView(TextClock(this).apply {
            format12Hour = "h:mm"
            format24Hour = "HH:mm"
            textSize = 78f
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            setShadowLayer(4f, 0f, 2f, Color.argb(120, 0, 0, 0))
        })
        infoCol.addView(TextClock(this).apply {
            format12Hour = "EEEE, MMMM d · a"
            format24Hour = "EEEE, MMMM d"
            textSize = 20f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.NORMAL)
            setTextColor(ColorUtils.blendARGB(Color.WHITE, tokens.accentColor, 0.25f))
            setShadowLayer(2f, 0f, 1f, Color.argb(120, 0, 0, 0))
        })
        val cachedWeather = prefs.getCachedWeatherSummary()
        if (cachedWeather.isNotBlank()) {
            infoCol.addView(TextView(this).apply {
                text = cachedWeather
                textSize = 15f
                setTextColor(Color.argb(230, 240, 246, 255))
                setPadding(0, dp(6), 0, 0)
            })
        }
        root.addView(infoCol)

        val hintPill = LiquidGlassCardView(this).apply {
            setCornerRadiusDp(22f)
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
            text = if (customBitmap != null) "Ambient Mode · Any key to exit"
            else "${natureScenes[sceneIdx].displayName} · ◀ / ▶ Scene · OK/Back to exit"
            textSize = 12.5f
            setTextColor(Color.WHITE)
        }
        hintPill.addView(hintTextView)
        root.addView(hintPill)

        setContentView(root)
    }

    private fun cycleNatureScene(delta: Int) {
        if (customBitmap != null) {
            TvTransitions.finishSmooth(this)
            return
        }
        sceneIdx = (sceneIdx + delta + natureScenes.size) % natureScenes.size
        val nextStyle = natureScenes[sceneIdx]
        val nextTokens = ThemeEngine.resolve(
            baseConfig.copy(wallpaperStyle = nextStyle, backgroundDimAlpha = 0.16f),
            lowRamMode = lowRam
        )
        backdropView.applyTheme(nextTokens, null, lowRam)
        hintTextView.text = "${nextStyle.displayName} · ◀ / ▶ Scene · OK/Back to exit"
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> cycleNatureScene(-1)
                KeyEvent.KEYCODE_DPAD_RIGHT -> cycleNatureScene(+1)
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
        if (!tokens.reduceMotion && tokens.animationSpeed > 0f) {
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

        if (showAuroraOverlay) {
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
}
