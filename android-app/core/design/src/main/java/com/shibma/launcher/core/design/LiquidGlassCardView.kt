package com.shibma.launcher.core.design

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import androidx.annotation.ColorInt

/**
 * Optical Liquid Glass container built for Android 7.1.2+ (API 24+) TV boxes.
 *
 * Implements:
 * - Translucent tinted glass depth & thickness inner meniscus
 * - Optical rounded-corner light concentration & refraction illusion along edges
 * - Prismatic Red/Cyan/Blue/Violet chromatic dispersion sweep rim
 * - Fresnel focus-dependent edge brightening & subtle moving light streak
 * - Automatic Low RAM / static mode throttling
 */
class LiquidGlassCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private var tokens: ThemeTokens = ThemeEngine.resolve()
    private var explicitCornerDp: Float? = null
    private var strokeWidthPx: Float = dp(1.5f)
    private var sweepPhase: Float = 0f

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cornerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val focusGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val clipPath = Path()

    private val boundsRect = RectF()
    private val innerRimRect = RectF()
    private val sweepBandRect = RectF()
    private var animateFocusScale = true
    private var streakAnimator: ValueAnimator? = null

    init {
        setWillNotDraw(false)
        clipToPadding = false
    }

    fun applyTheme(newTokens: ThemeTokens, lowRamMode: Boolean = false) {
        tokens = newTokens
        animateFocusScale = !lowRamMode && newTokens.animationSpeed > 0f
        rebuildShaders(width, height)
        updateHighlightAnimation(lowRamMode)
        invalidate()
    }

    fun setCornerRadiusDp(radiusDp: Float) {
        explicitCornerDp = radiusDp
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShaders(w, h)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateHighlightAnimation(lowRamMode = tokens.glass.highlightSpeed <= 0f)
    }

    override fun onDetachedFromWindow() {
        stopStreakAnimator()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != View.VISIBLE) {
            stopStreakAnimator()
        } else {
            updateHighlightAnimation(lowRamMode = tokens.glass.highlightSpeed <= 0f)
        }
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        val focusedNow = isFocused || hasFocus()
        if (animateFocusScale) {
            val target = if (focusedNow) 1.045f else 1.0f
            animate().scaleX(target).scaleY(target).setDuration((140f / tokens.animationSpeed.coerceAtLeast(0.5f)).toLong()).start()
        } else {
            scaleX = 1f
            scaleY = 1f
        }
        invalidate()
    }

    private fun updateHighlightAnimation(lowRamMode: Boolean) {
        val g = tokens.glass
        val shouldSweep = !lowRamMode &&
            isAttachedToWindow &&
            visibility == View.VISIBLE &&
            g.highlightSpeed > 0.05f &&
            g.reflectionIntensity > 0.15f &&
            isFocused

        if (!shouldSweep) {
            stopStreakAnimator()
            return
        }
        if (streakAnimator?.isRunning == true) return
        streakAnimator = ValueAnimator.ofFloat(-0.35f, 1.35f).apply {
            duration = (2400f / g.highlightSpeed.coerceIn(0.3f, 2f)).toLong()
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                sweepPhase = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopStreakAnimator() {
        streakAnimator?.cancel()
        streakAnimator = null
    }

    private fun resolvedCornerPx(): Float {
        val base = explicitCornerDp ?: tokens.cornerRadiusDp
        val halfMin = (width.coerceAtMost(height)) * 0.5f
        return if (halfMin > 0f) dp(base).coerceAtMost(halfMin) else dp(base)
    }

    private fun rebuildShaders(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val g = tokens.glass

        val topAlpha = (84 * g.reflectionIntensity).toInt().coerceIn(0, 255)
        val midAlpha = (24 * g.glassThickness).toInt().coerceIn(0, 140)
        val bottomAlpha = (36 * g.ambientGlow).toInt().coerceIn(0, 200)
        sheenPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            h.toFloat(),
            intArrayOf(
                Color.argb(topAlpha, 255, 255, 255),
                Color.argb(midAlpha, 255, 255, 255),
                Color.TRANSPARENT,
                withAlpha(tokens.secondaryAccentColor, bottomAlpha)
            ),
            floatArrayOf(0f, 0.16f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        val dispAlpha = (225 * g.edgeBrightness).toInt().coerceIn(28, 255)
        val cornerBoost = g.cornerIllumination.coerceIn(0.2f, 1.5f)
        val whiteCorner = withAlpha(Color.WHITE, (dispAlpha * 0.92f * cornerBoost).toInt().coerceIn(40, 255))
        val prismColors = if (g.chromaticDispersion >= 0.40f) {
            intArrayOf(
                withAlpha(0xFF38BDF8.toInt(), dispAlpha),
                whiteCorner,
                withAlpha(0xFFF43F5E.toInt(), (dispAlpha * 0.72f * g.chromaticDispersion.coerceAtMost(1.4f)).toInt()),
                withAlpha(0xFFA855F7.toInt(), (dispAlpha * 0.90f * g.chromaticDispersion.coerceAtMost(1.4f)).toInt()),
                whiteCorner,
                withAlpha(0xFF2563EB.toInt(), dispAlpha),
                withAlpha(0xFF38BDF8.toInt(), dispAlpha)
            )
        } else {
            intArrayOf(
                withAlpha(tokens.accentColor, dispAlpha),
                whiteCorner,
                withAlpha(tokens.accentColor, dispAlpha)
            )
        }

        rimPaint.shader = SweepGradient(w * 0.5f, h * 0.5f, prismColors, null)
        rimPaint.strokeWidth = strokeWidthPx * g.glassThickness.coerceIn(0.6f, 1.9f)

        // Concentrates refractive inner light arc along top-left & bottom-right corners
        cornerGlowPaint.strokeWidth = dp(2.0f) * g.glassThickness.coerceIn(0.7f, 1.6f)
        cornerGlowPaint.shader = LinearGradient(
            0f,
            0f,
            w.toFloat(),
            h.toFloat(),
            intArrayOf(
                withAlpha(Color.WHITE, (170 * g.cornerIllumination * g.refractionIntensity.coerceAtMost(1.4f)).toInt().coerceIn(0, 255)),
                Color.TRANSPARENT,
                withAlpha(tokens.accentColor, (150 * g.cornerIllumination * g.fresnelIntensity.coerceAtMost(1.4f)).toInt().coerceIn(0, 255))
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        focusGlowPaint.strokeWidth = dp(tokens.focusBorderWidthDp)
        focusGlowPaint.color = withAlpha(
            tokens.accentColor,
            (235 * g.fresnelIntensity).toInt().coerceIn(50, 255)
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) {
            super.onDraw(canvas)
            return
        }
        val focusedNow = isFocused || hasFocus()
        val r = resolvedCornerPx()
        val halfStroke = rimPaint.strokeWidth * 0.5f
        boundsRect.set(halfStroke, halfStroke, width - halfStroke, height - halfStroke)
        val inset = dp(2.2f)
        innerRimRect.set(inset, inset, width - inset, height - inset)

        bodyPaint.color = if (focusedNow) tokens.focusedSurfaceColor else tokens.surfaceColor
        canvas.drawRoundRect(boundsRect, r, r, bodyPaint)
        canvas.drawRoundRect(boundsRect, r, r, sheenPaint)

        // Animated light sweep clipped inside the glass silhouette when focused
        if (focusedNow && streakAnimator?.isRunning == true) {
            clipPath.reset()
            clipPath.addRoundRect(boundsRect, r, r, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)
            val streakX = width * sweepPhase
            val bandW = (width * 0.42f).coerceAtLeast(dp(36f))
            sweepBandRect.set(streakX - bandW, 0f, streakX + bandW, height.toFloat())
            sweepPaint.shader = LinearGradient(
                streakX - bandW,
                0f,
                streakX + bandW,
                height.toFloat(),
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb((65 * tokens.glass.reflectionIntensity).toInt().coerceIn(0, 180), 255, 255, 255),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(sweepBandRect, sweepPaint)
            canvas.restore()
        }

        val innerCorner = (r - dp(1.5f)).coerceAtLeast(2f)
        canvas.drawRoundRect(innerRimRect, innerCorner, innerCorner, cornerGlowPaint)
        canvas.drawRoundRect(boundsRect, r, r, rimPaint)

        if (focusedNow) {
            canvas.drawRoundRect(innerRimRect, innerCorner, innerCorner, focusGlowPaint)
        }
        super.onDraw(canvas)
    }

    private fun withAlpha(@ColorInt color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
