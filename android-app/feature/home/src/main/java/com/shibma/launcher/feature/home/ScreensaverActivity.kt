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
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvTransitions
import com.shibma.launcher.core.design.WallpaperDecoder
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs

/**
 * Apple TV Aerial-inspired Ambient & Screensaver Mode:
 * - Zero bitmap animations: fluid aurora waves + lightweight geometric dust motes (< 1 KB RAM)
 * - Unboxed bottom-left ultra-light editorial clock, date & live cached weather summary
 * - Exits smoothly on any remote key press or screen touch
 */
class ScreensaverActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = ShibmaPrefs(this)
        val snap = LowRamMonitor.readSnapshot(this)
        val lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        val cfg = prefs.getThemeConfig()
        val wp: Bitmap? = if (cfg.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && !cfg.customWallpaperUri.isNullOrBlank()) {
            WallpaperDecoder.decodeSampled(this, cfg.customWallpaperUri!!, 1280, 720)
        } else {
            null
        }
        val tokens = ThemeEngine.resolve(cfg, lowRamMode = lowRam)
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val root = FrameLayout(this)
        root.addView(LiquidGlassBackdropView(this).apply { applyTheme(tokens, wp, lowRam) })
        if (wp == null) {
            root.addView(AerialHorizonView(this, tokens, lowRam))
        }

        // Bottom-left Apple TV Aerial editorial typography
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
            textSize = 76f
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            setShadowLayer(12f, 0f, 3f, Color.argb(140, 0, 0, 0))
        })
        infoCol.addView(TextClock(this).apply {
            format12Hour = "EEEE, MMMM d · a"
            format24Hour = "EEEE, MMMM d"
            textSize = 19f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.NORMAL)
            setTextColor(ColorUtils.blendARGB(Color.WHITE, tokens.accentColor, 0.35f))
            setShadowLayer(8f, 0f, 2f, Color.argb(140, 0, 0, 0))
        })
        val cachedWeather = prefs.getCachedWeatherSummary()
        if (cachedWeather.isNotBlank()) {
            infoCol.addView(TextView(this).apply {
                text = cachedWeather
                textSize = 14f
                setTextColor(Color.argb(215, 226, 232, 240))
                setPadding(0, dp(6), 0, 0)
            })
        }
        root.addView(infoCol)

        // Bottom-right subtle glass hint pill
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
        hintPill.addView(TextView(this).apply {
            text = "Shibma Aerial Ambient · Press any key"
            textSize = 12f
            setTextColor(tokens.secondaryTextColor)
        })
        root.addView(hintPill)

        setContentView(root)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP) {
            TvTransitions.finishSmooth(this)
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
    private val lowRam: Boolean
) : View(context) {

    private val wavePaint1 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wavePaint2 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wavePath = Path()
    private var phase = 0.2f
    private var animator: ValueAnimator? = null

    private val starX = FloatArray(26) { ((it * 73 + 19) % 100) / 100f }
    private val starY = FloatArray(26) { ((it * 41 + 11) % 72) / 100f }
    private val starR = FloatArray(26) { 1.2f + (it % 3) * 0.8f }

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

        // Delicate floating stars / luminous motes
        for (i in starX.indices) {
            val sx = ((starX[i] + phase * 0.015f) % 1f) * w
            val sy = starY[i] * h
            val twinkle = (0.45f + 0.55f * kotlin.math.sin(phase + i)).coerceIn(0.2f, 1f)
            starPaint.color = Color.argb((125 * twinkle).toInt(), 255, 255, 255)
            canvas.drawCircle(sx, sy, starR[i] * resources.displayMetrics.density, starPaint)
        }

        // First fluid aurora horizon band
        drawRibbon(
            canvas = canvas,
            paint = wavePaint1,
            w = w,
            h = h,
            baseY = h * 0.56f,
            amp = h * 0.09f,
            freq = 1.6f,
            phaseShift = phase,
            cStart = ColorUtils.setAlphaComponent(tokens.accentColor, 68),
            cEnd = ColorUtils.setAlphaComponent(tokens.secondaryAccentColor, 28)
        )

        // Second overlapping deeper prism horizon
        drawRibbon(
            canvas = canvas,
            paint = wavePaint2,
            w = w,
            h = h,
            baseY = h * 0.68f,
            amp = h * 0.07f,
            freq = 2.1f,
            phaseShift = -phase * 0.85f + 1.2f,
            cStart = ColorUtils.setAlphaComponent(tokens.secondaryAccentColor, 54),
            cEnd = ColorUtils.setAlphaComponent(tokens.accentColor, 16)
        )
    }

    private fun drawRibbon(
        canvas: Canvas,
        paint: Paint,
        w: Float,
        h: Float,
        baseY: Float,
        amp: Float,
        freq: Float,
        phaseShift: Float,
        cStart: Int,
        cEnd: Int
    ) {
        wavePath.reset()
        wavePath.moveTo(0f, h)
        val steps = 16
        for (i in 0..steps) {
            val frac = i.toFloat() / steps
            val x = frac * w
            val y = baseY + kotlin.math.sin(frac * freq * Math.PI.toFloat() + phaseShift) * amp
            wavePath.lineTo(x, y)
        }
        wavePath.lineTo(w, h)
        wavePath.close()
        paint.shader = LinearGradient(0f, baseY - amp, 0f, h, cStart, cEnd, Shader.TileMode.CLAMP)
        canvas.drawPath(wavePath, paint)
    }
}
