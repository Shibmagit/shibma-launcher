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
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import androidx.annotation.ColorInt

/**
 * Flagship Optical Liquid Glass container for TV & mobile:
 * - At rest: calm, crisp smoked obsidian / frosted glass with subtle top-edge sheen (zero visual noise)
 * - On focus / hover: smooth spring scale (1.065x), outer ambient bloom, high-contrast Fresnel glow,
 *   prismatic spectral SweepGradient refraction rim, corner light concentration & optional moving glint
 */
class LiquidGlassCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private var tokens: ThemeTokens = ThemeEngine.resolve()
    private var explicitCornerDp: Float? = null
    private var tintOverrideColor: Int? = null
    private var alwaysShowPrismaticRim = false
    private var sweepPhase: Float = 0f

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val tintOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val restRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val focusOuterAuraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val cornerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val prismRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val clipPath = Path()

    private val boundsRect = RectF()
    private val innerRimRect = RectF()
    private val outerAuraRect = RectF()
    private val sweepBandRect = RectF()
    private var animateFocusScale = true
    private var streakAnimator: ValueAnimator? = null
    private val overshoot = OvershootInterpolator(1.4f)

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

    fun setBrandTintColor(@ColorInt color: Int?) {
        tintOverrideColor = color
        rebuildShaders(width, height)
        invalidate()
    }

    fun setAlwaysHighlightGlass(alwaysShow: Boolean) {
        alwaysShowPrismaticRim = alwaysShow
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
        elevation = if (focusedNow) dp(12f) else dp(2f)
        if (animateFocusScale) {
            val target = if (focusedNow) 1.06f else 1.0f
            animate()
                .scaleX(target)
                .scaleY(target)
                .setInterpolator(if (focusedNow) overshoot else null)
                .setDuration((165f / tokens.animationSpeed.coerceAtLeast(0.5f)).toLong())
                .start()
        } else {
            scaleX = 1f
            scaleY = 1f
        }
        updateHighlightAnimation(lowRamMode = tokens.glass.highlightSpeed <= 0f)
        invalidate()
    }

    private fun updateHighlightAnimation(lowRamMode: Boolean) {
        val g = tokens.glass
        val shouldSweep = !lowRamMode &&
            isAttachedToWindow &&
            visibility == View.VISIBLE &&
            g.highlightSpeed > 0.05f &&
            g.reflectionIntensity > 0.15f &&
            (isFocused || hasFocus())

        if (!shouldSweep) {
            stopStreakAnimator()
            return
        }
        if (streakAnimator?.isRunning == true) return
        streakAnimator = ValueAnimator.ofFloat(-0.35f, 1.35f).apply {
            duration = (2200f / g.highlightSpeed.coerceIn(0.3f, 2f)).toLong()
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
        val primaryAccent = tintOverrideColor ?: tokens.accentColor

        val brandTint = tintOverrideColor
        if (brandTint != null) {
            tintOverlayPaint.shader = LinearGradient(
                0f,
                0f,
                w.toFloat(),
                h.toFloat(),
                intArrayOf(
                    withAlpha(brandTint, if (tokens.isDark) 78 else 48),
                    withAlpha(tokens.secondaryAccentColor, if (tokens.isDark) 36 else 22),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            tintOverlayPaint.shader = null
        }

        val topAlpha = (74 * g.reflectionIntensity).toInt().coerceIn(0, 220)
        val midAlpha = (20 * g.glassThickness).toInt().coerceIn(0, 120)
        val bottomAlpha = (32 * g.ambientGlow).toInt().coerceIn(0, 180)
        sheenPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            h.toFloat(),
            intArrayOf(
                Color.argb(topAlpha, 255, 255, 255),
                Color.argb(midAlpha, 255, 255, 255),
                Color.TRANSPARENT,
                withAlpha(primaryAccent, bottomAlpha)
            ),
            floatArrayOf(0f, 0.16f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        // Subtle calm hairline rim when unfocused so UI remains clean and uncluttered
        restRimPaint.strokeWidth = dp(1.0f) * g.glassThickness.coerceIn(0.6f, 1.5f)
        restRimPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            h.toFloat(),
            intArrayOf(
                Color.argb(if (tokens.isDark) 82 else 190, 255, 255, 255),
                Color.argb(if (tokens.isDark) 24 else 55, 255, 255, 255),
                Color.argb(if (tokens.isDark) 42 else 90, 255, 255, 255)
            ),
            null,
            Shader.TileMode.CLAMP
        )

        // Rich prismatic edge dispersion & corner refraction shown on focus or featured glass panels
        val dispAlpha = (240 * g.edgeBrightness).toInt().coerceIn(45, 255)
        val cornerBoost = g.cornerIllumination.coerceIn(0.3f, 1.5f)
        val whiteCorner = withAlpha(Color.WHITE, (dispAlpha * 0.96f * cornerBoost).toInt().coerceIn(60, 255))
        val prismColors = if (g.chromaticDispersion >= 0.35f) {
            intArrayOf(
                withAlpha(0xFF38BDF8.toInt(), dispAlpha),
                whiteCorner,
                withAlpha(0xFFF43F5E.toInt(), (dispAlpha * 0.78f * g.chromaticDispersion.coerceAtMost(1.4f)).toInt()),
                withAlpha(0xFFA855F7.toInt(), (dispAlpha * 0.92f * g.chromaticDispersion.coerceAtMost(1.4f)).toInt()),
                whiteCorner,
                withAlpha(primaryAccent, dispAlpha),
                withAlpha(0xFF38BDF8.toInt(), dispAlpha)
            )
        } else {
            intArrayOf(whiteCorner, withAlpha(primaryAccent, dispAlpha), whiteCorner)
        }

        prismRimPaint.shader = SweepGradient(w * 0.5f, h * 0.5f, prismColors, null)
        prismRimPaint.strokeWidth = dp(tokens.focusBorderWidthDp.coerceAtLeast(2.0f)) * g.glassThickness.coerceIn(0.75f, 1.45f)

        cornerGlowPaint.strokeWidth = dp(2.2f) * g.glassThickness.coerceIn(0.7f, 1.5f)
        cornerGlowPaint.shader = LinearGradient(
            0f,
            0f,
            w.toFloat(),
            h.toFloat(),
            intArrayOf(
                withAlpha(Color.WHITE, (195 * g.cornerIllumination * g.refractionIntensity.coerceAtMost(1.4f)).toInt().coerceIn(0, 255)),
                Color.TRANSPARENT,
                withAlpha(primaryAccent, (175 * g.cornerIllumination * g.fresnelIntensity.coerceAtMost(1.4f)).toInt().coerceIn(0, 255))
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        focusOuterAuraPaint.strokeWidth = dp(5.5f)
        focusOuterAuraPaint.color = withAlpha(primaryAccent, (75 * g.fresnelIntensity).toInt().coerceIn(20, 120))
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) {
            super.onDraw(canvas)
            return
        }
        val focusedNow = isFocused || hasFocus()
        val r = resolvedCornerPx()
        val halfStroke = restRimPaint.strokeWidth * 0.5f
        boundsRect.set(halfStroke, halfStroke, width - halfStroke, height - halfStroke)
        val inset = dp(2.2f)
        innerRimRect.set(inset, inset, width - inset, height - inset)

        bodyPaint.color = if (focusedNow) tokens.focusedSurfaceColor else tokens.surfaceColor
        canvas.drawRoundRect(boundsRect, r, r, bodyPaint)
        if (tintOverlayPaint.shader != null) {
            canvas.drawRoundRect(boundsRect, r, r, tintOverlayPaint)
        }
        canvas.drawRoundRect(boundsRect, r, r, sheenPaint)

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
                    Color.argb((78 * tokens.glass.reflectionIntensity).toInt().coerceIn(0, 180), 255, 255, 255),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(sweepBandRect, sweepPaint)
            canvas.restore()
        }

        if (focusedNow || alwaysShowPrismaticRim) {
            val innerCorner = (r - dp(1.5f)).coerceAtLeast(2f)
            if (focusedNow) {
                outerAuraRect.set(dp(1f), dp(1f), width - dp(1f), height - dp(1f))
                canvas.drawRoundRect(outerAuraRect, r, r, focusOuterAuraPaint)
            }
            canvas.drawRoundRect(innerRimRect, innerCorner, innerCorner, cornerGlowPaint)
            canvas.drawRoundRect(boundsRect, r, r, prismRimPaint)
        } else {
            canvas.drawRoundRect(boundsRect, r, r, restRimPaint)
        }
        super.onDraw(canvas)
    }

    private fun withAlpha(@ColorInt color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
