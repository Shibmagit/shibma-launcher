package com.shibma.launcher.core.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.widget.FrameLayout

/**
 * Lightweight native optical Liquid Glass container built for Android 7.1.2+ (API 24+)
 * without allocating extra per-card offscreen framebuffers under Legacy Glass.
 *
 * Renders:
 * - Translucent tinted glass body with rounded corners
 * - Top meniscus reflection & inner glass thickness gradient
 * - Chromatic R/B/violet prismatic sweep rim around corners
 * - D-pad focus-driven Fresnel edge illumination & subtle scale feedback
 */
class LiquidGlassCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private var tokens: ThemeTokens = ThemeEngine.resolve()
    private var cornerRadiusPx: Float = dp(18f)
    private var strokeWidthPx: Float = dp(1.5f)

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val focusGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private val boundsRect = RectF()
    private val innerRimRect = RectF()
    private var animateFocusScale = true

    init {
        setWillNotDraw(false)
        clipToPadding = false
    }

    fun applyTheme(newTokens: ThemeTokens, lowRamMode: Boolean = false) {
        tokens = newTokens
        animateFocusScale = !lowRamMode
        rebuildShaders(width, height)
        invalidate()
    }

    fun setCornerRadiusDp(radiusDp: Float) {
        cornerRadiusPx = dp(radiusDp)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShaders(w, h)
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        val focusedNow = isFocused || hasFocus()
        if (animateFocusScale) {
            val target = if (focusedNow) 1.045f else 1.0f
            animate().scaleX(target).scaleY(target).setDuration(130L).start()
        } else {
            scaleX = 1f
            scaleY = 1f
        }
        invalidate()
    }

    private fun rebuildShaders(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val g = tokens.glass

        sheenPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            h.toFloat(),
            intArrayOf(
                Color.argb((72 * g.reflectionIntensity).toInt().coerceIn(0, 255), 255, 255, 255),
                Color.TRANSPARENT,
                Color.argb((26 * g.reflectionIntensity).toInt().coerceIn(0, 255), 255, 255, 255)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )

        val dispAlpha = (210 * g.edgeBrightness).toInt().coerceIn(30, 255)
        val prismColors = if (g.chromaticDispersion >= 0.45f) {
            intArrayOf(
                withAlpha(0xFF38BDF8.toInt(), dispAlpha),
                withAlpha(0xFFFFFFFF.toInt(), (dispAlpha * 0.95f).toInt()),
                withAlpha(0xFFA855F7.toInt(), (dispAlpha * 0.85f).toInt()),
                withAlpha(0xFFF43F5E.toInt(), (dispAlpha * 0.55f).toInt()),
                withAlpha(0xFFFFFFFF.toInt(), (dispAlpha * 0.72f).toInt()),
                withAlpha(0xFF38BDF8.toInt(), dispAlpha)
            )
        } else {
            intArrayOf(
                withAlpha(tokens.accentColor, dispAlpha),
                withAlpha(Color.WHITE, (dispAlpha * 0.55f).toInt()),
                withAlpha(tokens.accentColor, dispAlpha)
            )
        }

        rimPaint.shader = SweepGradient(w * 0.5f, h * 0.5f, prismColors, null)
        rimPaint.strokeWidth = strokeWidthPx * g.glassThickness.coerceIn(0.7f, 1.6f)

        focusGlowPaint.strokeWidth = dp(2.4f)
        focusGlowPaint.color = withAlpha(tokens.accentColor, (220 * g.fresnelIntensity).toInt().coerceIn(40, 255))
    }

    override fun onDraw(canvas: Canvas) {
        val focusedNow = isFocused || hasFocus()
        val halfStroke = rimPaint.strokeWidth * 0.5f
        boundsRect.set(halfStroke, halfStroke, width - halfStroke, height - halfStroke)
        innerRimRect.set(
            strokeWidthPx * 1.5f,
            strokeWidthPx * 1.5f,
            width - strokeWidthPx * 1.5f,
            height - strokeWidthPx * 1.5f
        )

        bodyPaint.color = if (focusedNow) tokens.focusedSurfaceColor else tokens.surfaceColor
        canvas.drawRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, bodyPaint)
        canvas.drawRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, sheenPaint)
        canvas.drawRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, rimPaint)

        if (focusedNow) {
            canvas.drawRoundRect(innerRimRect, (cornerRadiusPx - dp(1f)).coerceAtLeast(2f), (cornerRadiusPx - dp(1f)).coerceAtLeast(2f), focusGlowPaint)
        }
        super.onDraw(canvas)
    }

    private fun withAlpha(@ColorInt color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
