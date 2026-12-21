package com.shibma.launcher.core.design

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.graphics.ColorUtils

/**
 * Full-screen Apple TV / Optical cinema backdrop view.
 *
 * - Legacy Glass (API 24+): hardware-accelerated Canvas aurora mesh, radial studio key light, and soft edge vignette
 * - Advanced Glass (API 31+): applies GPU RenderEffect blur over custom wallpapers when enabled
 * - Low RAM Mode: zero background drift loops while preserving reactive brand color crossfades
 */
class LiquidGlassBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var tokens: ThemeTokens = ThemeEngine.resolve()
    private var wallpaperBitmap: Bitmap? = null
    private var dynamicFocusAccent: Int? = null
    private var activeGlowColor: Int = tokens.accentColor
    private var focusColorAnimator: ValueAnimator? = null
    private var driftPhase = 0.25f
    private var driftAnimator: ValueAnimator? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val srcRect = Rect()
    private val dstRect = Rect()

    fun applyTheme(newTokens: ThemeTokens, wallpaper: Bitmap? = null, lowRamMode: Boolean = false) {
        tokens = newTokens
        wallpaperBitmap = wallpaper
        if (dynamicFocusAccent == null) activeGlowColor = newTokens.accentColor
        applyAdvancedGpuBlurIfEnabled(lowRamMode)
        updateDriftAnimation(lowRamMode)
        invalidate()
    }

    /**
     * Smoothly shifts the primary ambient halo to match the currently focused app's brand color.
     */
    fun setReactiveFocusAccent(color: Int?, lowRamMode: Boolean) {
        val target = color ?: tokens.accentColor
        if (target == dynamicFocusAccent) return
        dynamicFocusAccent = color
        focusColorAnimator?.cancel()
        if (tokens.reduceMotion || tokens.animationSpeed <= 0f) {
            activeGlowColor = target
            invalidate()
            return
        }
        focusColorAnimator = ValueAnimator.ofObject(ArgbEvaluator(), activeGlowColor, target).apply {
            duration = if (lowRamMode) 220L else 360L
            addUpdateListener { anim ->
                activeGlowColor = anim.animatedValue as Int
                invalidate()
            }
            start()
        }
    }

    private fun applyAdvancedGpuBlurIfEnabled(lowRamMode: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val blurDp = tokens.glass.blurRadiusDp
        val useAdvancedBlur = !lowRamMode &&
            tokens.glass.profile == GlassProfile.ADVANCED_GPU &&
            blurDp > 0.5f &&
            wallpaperBitmap != null
        if (useAdvancedBlur) {
            val px = (blurDp * resources.displayMetrics.density).coerceIn(1f, 48f)
            setRenderEffect(RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP))
        } else {
            setRenderEffect(null)
        }
    }

    private fun updateDriftAnimation(lowRamMode: Boolean) {
        val shouldAnimate = !lowRamMode &&
            !tokens.reduceMotion &&
            isAttachedToWindow &&
            visibility == View.VISIBLE &&
            tokens.animationSpeed > 0.05f &&
            tokens.wallpaperStyle != WallpaperStyle.DEEP_OBSIDIAN &&
            !tokens.wallpaperStyle.isNatureScene &&
            wallpaperBitmap == null

        if (!shouldAnimate) {
            driftAnimator?.cancel()
            driftAnimator = null
            return
        }
        if (driftAnimator?.isRunning == true) return
        driftAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (18000f / tokens.animationSpeed.coerceIn(0.3f, 2f)).toLong()
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = LinearInterpolator()
            addUpdateListener {
                driftPhase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateDriftAnimation(lowRamMode = tokens.lowRamMode)
    }

    override fun onDetachedFromWindow() {
        driftAnimator?.cancel()
        driftAnimator = null
        focusColorAnimator?.cancel()
        focusColorAnimator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return

        canvas.drawColor(tokens.backgroundColor)
        val wp = wallpaperBitmap
        if (wp != null && !wp.isRecycled && (tokens.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE || tokens.wallpaperStyle.isStockPhoto)) {
            srcRect.set(0, 0, wp.width, wp.height)
            dstRect.set(0, 0, width, height)
            canvas.drawBitmap(wp, srcRect, dstRect, bgPaint)
            val dimAlpha = (tokens.backgroundDimAlpha.coerceIn(0f, 0.9f) * 255f).toInt()
            canvas.drawColor(Color.argb(dimAlpha, 0, 0, 0))
            drawCinemaVignette(canvas)
            return
        }

        if (tokens.wallpaperStyle.isNatureScene) {
            val natureBmp = NatureWallpaperRenderer.getOrRender(
                style = tokens.wallpaperStyle,
                accentHint = activeGlowColor,
                lowRam = tokens.lowRamMode
            )
            if (natureBmp != null && !natureBmp.isRecycled) {
                srcRect.set(0, 0, natureBmp.width, natureBmp.height)
                dstRect.set(0, 0, width, height)
                canvas.drawBitmap(natureBmp, srcRect, dstRect, bgPaint)
                val dimAlpha = (tokens.backgroundDimAlpha.coerceIn(0.10f, 0.78f) * 255f).toInt()
                canvas.drawColor(Color.argb(dimAlpha, 4, 8, 18))
                drawCinemaVignette(canvas)
                return
            }
        }

        val w = width.toFloat()
        val h = height.toFloat()
        val glow = tokens.glass.ambientGlow.coerceIn(0f, 1.5f)
        when (tokens.wallpaperStyle) {
            WallpaperStyle.DEEP_OBSIDIAN,
            WallpaperStyle.ALPINE_TWILIGHT,
            WallpaperStyle.AURORA_FOREST,
            WallpaperStyle.OCEAN_HORIZON,
            WallpaperStyle.DESERT_NIGHT,
            WallpaperStyle.PHOTO_ALPINE_LAKE,
            WallpaperStyle.PHOTO_REDWOOD_FOREST,
            WallpaperStyle.PHOTO_WATERFALL,
            WallpaperStyle.PHOTO_SAVANNA_DUSK,
            WallpaperStyle.PHOTO_SNOW_LEOPARD,
            WallpaperStyle.PHOTO_BENGAL_TIGER,
            WallpaperStyle.PHOTO_FOREST_STAG,
            WallpaperStyle.PHOTO_HUMPBACK_WHALE -> Unit
            WallpaperStyle.AURORA_WAVE -> {
                bgPaint.shader = LinearGradient(
                    0f,
                    0f,
                    w,
                    h,
                    intArrayOf(
                        tokens.backgroundColor,
                        ColorUtils.setAlphaComponent(activeGlowColor, (90 * glow).toInt().coerceIn(0, 195)),
                        ColorUtils.setAlphaComponent(tokens.secondaryAccentColor, (72 * glow).toInt().coerceIn(0, 170)),
                        tokens.backgroundColor
                    ),
                    floatArrayOf(0f, 0.36f, 0.68f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, bgPaint)
                bgPaint.shader = null
            }
            WallpaperStyle.CYBER_GRID -> {
                drawOrb(canvas, w * 0.2f, h * 0.22f, w * 0.48f, ColorUtils.setAlphaComponent(activeGlowColor, (92 * glow).toInt().coerceIn(0, 195)))
                drawOrb(canvas, w * 0.8f, h * 0.78f, w * 0.52f, ColorUtils.setAlphaComponent(tokens.secondaryAccentColor, (80 * glow).toInt().coerceIn(0, 180)))
                gridPaint.color = ColorUtils.setAlphaComponent(tokens.accentColor, 34)
                gridPaint.strokeWidth = 1f * resources.displayMetrics.density
                val step = 64f * resources.displayMetrics.density
                var x = step
                while (x < w) {
                    canvas.drawLine(x, 0f, x, h, gridPaint)
                    x += step
                }
                var y = step
                while (y < h) {
                    canvas.drawLine(0f, y, w, y, gridPaint)
                    y += step
                }
            }
            WallpaperStyle.AMBIENT_ORBS, WallpaperStyle.CUSTOM_IMAGE -> {
                // Apple TV top studio keylight wash behind Top Shelf
                val c1x = w * (0.20f + 0.14f * driftPhase)
                val c1y = h * (0.16f + 0.06f * driftPhase)
                val c2x = w * (0.82f - 0.16f * driftPhase)
                val c2y = h * (0.54f - 0.10f * driftPhase)
                val c3x = w * (0.44f + 0.18f * driftPhase)
                val c3y = h * 0.88f
                drawOrb(canvas, c1x, c1y, w * 0.62f, ColorUtils.setAlphaComponent(activeGlowColor, (118 * glow).toInt().coerceIn(0, 215)))
                drawOrb(canvas, c2x, c2y, w * 0.56f, ColorUtils.setAlphaComponent(tokens.secondaryAccentColor, (88 * glow).toInt().coerceIn(0, 185)))
                drawOrb(canvas, c3x, c3y, w * 0.50f, ColorUtils.setAlphaComponent(activeGlowColor, (66 * glow).toInt().coerceIn(0, 160)))
            }
        }
        drawCinemaVignette(canvas)
    }

    private fun drawCinemaVignette(canvas: Canvas) {
        if (!tokens.isDark) return
        val w = width.toFloat()
        val h = height.toFloat()
        vignettePaint.shader = RadialGradient(
            w * 0.5f,
            h * 0.42f,
            w.coerceAtLeast(h) * 0.78f,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(60, 2, 4, 10),
                Color.argb(145, 2, 3, 8)
            ),
            floatArrayOf(0.45f, 0.82f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, vignettePaint)
    }

    private fun drawOrb(canvas: Canvas, cx: Float, cy: Float, radius: Float, centerColor: Int) {
        if (Color.alpha(centerColor) <= 2) return
        orbPaint.shader = RadialGradient(
            cx,
            cy,
            radius.coerceAtLeast(10f),
            centerColor,
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, orbPaint)
    }
}
