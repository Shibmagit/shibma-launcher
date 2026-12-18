package com.shibma.launcher.core.design

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.annotation.ColorInt

/**
 * Apple TV / Optical Liquid Glass container:
 * - Clips all children cleanly inside rounded squircle geometry (banners never leak sharp corners)
 * - Renders convex 3D specular dome, dual dark/bright optical bevel rim, prismatic corner catchlights,
 *   and soft feathered ambient glow that animate smoothly via scalar [focusProgress]
 * - Tactile D-pad / touch press compression (0.955x) and one-shot arrival glint sweep with zero idle RAM bloat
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

    private var focusProgress: Float = 0f
    private var sweepPhase: Float = -0.5f
    private var isPressedDown = false

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val tintOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val baseSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val curvedDomePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val restRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val innerRecessPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val cornerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val prismRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val auraRing1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val auraRing2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val clipPath = Path()
    private val boundsRect = RectF()
    private val innerRimRect = RectF()
    private val recessRect = RectF()
    private val auraRect1 = RectF()
    private val auraRect2 = RectF()
    private val sweepBandRect = RectF()

    private var animateFocus = true
    private var focusAnimator: ValueAnimator? = null
    private var streakAnimator: ValueAnimator? = null

    private val springOvershoot = OvershootInterpolator(1.22f)
    private val easeOutCubic = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private val releaseEase = DecelerateInterpolator(1.5f)

    init {
        setWillNotDraw(false)
        clipToPadding = false
        clipChildren = false
    }

    fun applyTheme(newTokens: ThemeTokens, lowRamMode: Boolean = false) {
        tokens = newTokens
        animateFocus = !newTokens.reduceMotion && newTokens.animationSpeed > 0f
        rebuildShaders(width, height)
        if (!isFocused && !hasFocus()) {
            focusProgress = 0f
            scaleX = 1f
            scaleY = 1f
            translationY = 0f
        }
        invalidate()
    }

    fun setCornerRadiusDp(radiusDp: Float) {
        explicitCornerDp = radiusDp
        invalidate()
    }

    fun getResolvedCornerPx(): Float = resolvedCornerPx()

    fun getFocusScaleFactor(): Float = if (!animateFocus) 1.0f else 1.068f

    fun setBrandTintColor(@ColorInt color: Int?) {
        if (tintOverrideColor == color) return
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

    override fun onDetachedFromWindow() {
        focusAnimator?.cancel()
        focusAnimator = null
        stopStreakAnimator()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != View.VISIBLE) {
            focusAnimator?.cancel()
            stopStreakAnimator()
        }
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        val focusedNow = isFocused || hasFocus()
        elevation = if (focusedNow) dp(14f) else dp(2f)

        val targetFocus = if (focusedNow) 1f else 0f
        if (animateFocus) {
            animateFocusProgressTo(targetFocus)
            applyTransformForState(focusedNow, isPressedDown)
            if (focusedNow) {
                triggerSpecularGlint(continuous = !tokens.lowRamMode && tokens.glass.highlightSpeed > 0.12f)
            } else {
                stopStreakAnimator()
            }
        } else {
            focusProgress = targetFocus
            scaleX = if (focusedNow) 1.03f else 1.0f
            scaleY = if (focusedNow) 1.03f else 1.0f
            translationY = 0f
            stopStreakAnimator()
            invalidate()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (animateFocus && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)) {
            if (!isPressedDown) {
                isPressedDown = true
                applyTransformForState(isFocused || hasFocus(), true)
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (isPressedDown && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)) {
            isPressedDown = false
            applyTransformForState(isFocused || hasFocus(), false)
            triggerSpecularGlint(continuous = !tokens.lowRamMode && tokens.glass.highlightSpeed > 0.12f && (isFocused || hasFocus()))
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (animateFocus && isClickable) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isPressedDown = true
                    applyTransformForState(isFocused || hasFocus(), true)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (isPressedDown) {
                        isPressedDown = false
                        applyTransformForState(isFocused || hasFocus(), false)
                    }
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private fun applyTransformForState(focusedNow: Boolean, pressedNow: Boolean) {
        if (!animateFocus) return
        val speed = tokens.animationSpeed.coerceIn(0.6f, 1.8f)
        val targetScale = when {
            pressedNow -> 0.958f
            focusedNow -> 1.068f
            else -> 1.0f
        }
        val targetLiftY = when {
            pressedNow -> dp(0.5f)
            focusedNow && tokens.parallaxTilt -> -dp(2.5f)
            else -> 0f
        }
        val dur = when {
            pressedNow -> 68L
            focusedNow -> (175f / speed).toLong()
            else -> (145f / speed).toLong()
        }
        val interp = when {
            pressedNow -> releaseEase
            focusedNow -> springOvershoot
            else -> easeOutCubic
        }
        animate().cancel()
        animate()
            .scaleX(targetScale)
            .scaleY(targetScale)
            .translationY(targetLiftY)
            .setInterpolator(interp)
            .setDuration(dur)
            .start()
    }

    private fun animateFocusProgressTo(target: Float) {
        if (kotlin.math.abs(focusProgress - target) < 0.01f) {
            focusProgress = target
            invalidate()
            return
        }
        focusAnimator?.cancel()
        val speed = tokens.animationSpeed.coerceIn(0.6f, 1.8f)
        focusAnimator = ValueAnimator.ofFloat(focusProgress, target).apply {
            duration = (165f / speed).toLong()
            interpolator = easeOutCubic
            addUpdateListener { anim ->
                focusProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun triggerSpecularGlint(continuous: Boolean) {
        if (!animateFocus || !isAttachedToWindow || visibility != View.VISIBLE) return
        if (tokens.glass.reflectionIntensity <= 0.08f) return
        stopStreakAnimator()
        val g = tokens.glass
        streakAnimator = ValueAnimator.ofFloat(-0.4f, 1.4f).apply {
            if (continuous) {
                duration = (2400f / g.highlightSpeed.coerceIn(0.35f, 2f)).toLong()
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
            } else {
                // Single crisp 460ms arrival sweep on focus / click (0% idle overhead)
                duration = 460L
                repeatCount = 0
                interpolator = easeOutCubic
            }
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
        sweepPhase = -0.5f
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
                    withAlpha(brandTint, if (tokens.isDark) 86 else 52),
                    withAlpha(tokens.secondaryAccentColor, if (tokens.isDark) 42 else 24),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            tintOverlayPaint.shader = null
        }

        // Base glass depth gradient inside card body
        val topAlpha = (56 * g.reflectionIntensity).toInt().coerceIn(0, 175)
        val bottomTintAlpha = (30 * g.ambientGlow).toInt().coerceIn(0, 140)
        baseSheenPaint.shader = LinearGradient(
            0f,
            0f,
            w.toFloat() * 0.45f,
            h.toFloat(),
            intArrayOf(
                Color.argb(topAlpha, 255, 255, 255),
                Color.TRANSPARENT,
                withAlpha(primaryAccent, bottomTintAlpha)
            ),
            floatArrayOf(0f, 0.46f, 1f),
            Shader.TileMode.CLAMP
        )

        // Convex curved Apple Liquid Glass radial dome catchlight over upper-left quadrant
        val domeRadius = (w.coerceAtLeast(h) * 0.72f).coerceAtLeast(dp(24f))
        val domeAlpha = (58 * g.reflectionIntensity * g.refractionIntensity.coerceIn(0.4f, 1.4f)).toInt().coerceIn(10, 110)
        curvedDomePaint.shader = RadialGradient(
            w * 0.24f,
            -h * 0.14f,
            domeRadius,
            intArrayOf(
                Color.argb(domeAlpha, 255, 255, 255),
                Color.argb((domeAlpha * 0.28f).toInt(), 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        // Unfocused clean specular bevel rim
        restRimPaint.strokeWidth = dp(1.1f) * g.glassThickness.coerceIn(0.65f, 1.45f)
        restRimPaint.shader = LinearGradient(
            0f,
            0f,
            w * 0.2f,
            h.toFloat(),
            intArrayOf(
                Color.argb(if (tokens.isDark) 108 else 210, 255, 255, 255),
                Color.argb(if (tokens.isDark) 26 else 65, 255, 255, 255),
                Color.argb(if (tokens.isDark) 52 else 110, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        // Inner dark recess groove right inside top bevel -> creates tactile glass thickness
        innerRecessPaint.strokeWidth = dp(1.0f)
        innerRecessPaint.color = Color.argb(if (tokens.isDark) 58 else 24, 0, 0, 0)

        // Multi-stop optical prismatic dispersion edge rim when focused / featured
        val dispAlpha = (245 * g.edgeBrightness).toInt().coerceIn(55, 255)
        val cornerBoost = g.cornerIllumination.coerceIn(0.4f, 1.5f)
        val whiteCorner = withAlpha(Color.WHITE, (dispAlpha * cornerBoost).toInt().coerceIn(90, 255))
        val prismColors = if (g.chromaticDispersion >= 0.30f) {
            val prismMix = g.chromaticDispersion.coerceAtMost(1.35f)
            intArrayOf(
                withAlpha(0xFF38BDF8.toInt(), dispAlpha),
                whiteCorner,
                withAlpha(0xFFF43F5E.toInt(), (dispAlpha * 0.72f * prismMix).toInt().coerceIn(0, 255)),
                withAlpha(0xFFA855F7.toInt(), (dispAlpha * 0.88f * prismMix).toInt().coerceIn(0, 255)),
                whiteCorner,
                withAlpha(primaryAccent, dispAlpha),
                withAlpha(0xFF38BDF8.toInt(), dispAlpha)
            )
        } else {
            intArrayOf(whiteCorner, withAlpha(primaryAccent, dispAlpha), whiteCorner)
        }

        prismRimPaint.shader = SweepGradient(w * 0.5f, h * 0.5f, prismColors, null)
        prismRimPaint.strokeWidth = dp(tokens.focusBorderWidthDp.coerceAtLeast(1.8f)) * g.glassThickness.coerceIn(0.75f, 1.4f)

        cornerGlowPaint.strokeWidth = dp(1.8f) * g.glassThickness.coerceIn(0.7f, 1.4f)
        cornerGlowPaint.shader = LinearGradient(
            0f,
            0f,
            w.toFloat(),
            h.toFloat(),
            intArrayOf(
                withAlpha(Color.WHITE, (210 * g.cornerIllumination * g.refractionIntensity.coerceAtMost(1.4f)).toInt().coerceIn(0, 255)),
                Color.TRANSPARENT,
                withAlpha(primaryAccent, (185 * g.cornerIllumination * g.fresnelIntensity.coerceAtMost(1.4f)).toInt().coerceIn(0, 255))
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )

        // Two soft feathered concentric focus halo rings
        auraRing1Paint.strokeWidth = dp(3.0f)
        auraRing1Paint.color = withAlpha(primaryAccent, (92 * g.fresnelIntensity).toInt().coerceIn(25, 130))
        auraRing2Paint.strokeWidth = dp(6.5f)
        auraRing2Paint.color = withAlpha(primaryAccent, (36 * g.fresnelIntensity).toInt().coerceIn(10, 62))
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) {
            super.onDraw(canvas)
            return
        }
        val r = resolvedCornerPx()
        val inset = dp(0.75f)
        boundsRect.set(inset, inset, width - inset, height - inset)

        val focusVis = if (alwaysShowPrismaticRim) focusProgress.coerceAtLeast(0.7f) else focusProgress
        if (focusVis > 0.03f) {
            val baseA1 = (92 * tokens.glass.fresnelIntensity).toInt().coerceIn(24, 130)
            val baseA2 = (34 * tokens.glass.fresnelIntensity).toInt().coerceIn(8, 56)
            auraRing1Paint.alpha = (baseA1 * focusVis).toInt().coerceIn(0, 140)
            auraRing2Paint.alpha = (baseA2 * focusVis).toInt().coerceIn(0, 70)
            auraRect2.set(-dp(2.5f), -dp(2.5f), width + dp(2.5f), height + dp(2.5f))
            auraRect1.set(-dp(0.8f), -dp(0.8f), width + dp(0.8f), height + dp(0.8f))
            canvas.drawRoundRect(auraRect2, r + dp(2.5f), r + dp(2.5f), auraRing2Paint)
            canvas.drawRoundRect(auraRect1, r + dp(0.8f), r + dp(0.8f), auraRing1Paint)
        }

        bodyPaint.color = blendColor(tokens.surfaceColor, tokens.focusedSurfaceColor, focusProgress)
        canvas.drawRoundRect(boundsRect, r, r, bodyPaint)
        if (tintOverlayPaint.shader != null) {
            canvas.drawRoundRect(boundsRect, r, r, tintOverlayPaint)
        }
        canvas.drawRoundRect(boundsRect, r, r, baseSheenPaint)
        super.onDraw(canvas)
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) {
            super.dispatchDraw(canvas)
            return
        }
        val r = resolvedCornerPx()
        val inset = dp(0.75f)
        boundsRect.set(inset, inset, width - inset, height - inset)

        clipPath.reset()
        clipPath.addRoundRect(boundsRect, r, r, Path.Direction.CW)

        val saveCount = canvas.save()
        canvas.clipPath(clipPath)

        // Draw banners, icons & labels strictly clipped to rounded squircle
        super.dispatchDraw(canvas)

        // Overlay optical curved glass dome + arrival streak cleanly over children
        canvas.drawRoundRect(boundsRect, r, r, curvedDomePaint)

        if (sweepPhase > -0.4f && sweepPhase < 1.4f && streakAnimator != null) {
            val streakX = width * sweepPhase
            val bandW = (width * 0.34f).coerceAtLeast(dp(34f))
            sweepBandRect.set(streakX - bandW, 0f, streakX + bandW, height.toFloat())
            sweepPaint.shader = LinearGradient(
                streakX - bandW,
                0f,
                streakX + bandW,
                height.toFloat(),
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb((84 * tokens.glass.reflectionIntensity).toInt().coerceIn(0, 170), 255, 255, 255),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(sweepBandRect, sweepPaint)
        }

        // Sub-surface dark recess hairline right inside glass rim
        val recessInset = dp(1.8f)
        recessRect.set(recessInset, recessInset, width - recessInset, height - recessInset)
        canvas.drawRoundRect(recessRect, (r - recessInset).coerceAtLeast(2f), (r - recessInset).coerceAtLeast(2f), innerRecessPaint)

        // Smooth optical bevel rim transition (calm hairline -> luminous corner dispersion)
        val focusVis = if (alwaysShowPrismaticRim) focusProgress.coerceAtLeast(0.72f) else focusProgress
        if (focusVis < 0.99f) {
            restRimPaint.alpha = ((1f - focusVis * 0.85f) * 255f).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(boundsRect, r, r, restRimPaint)
        }
        if (focusVis > 0.02f) {
            val innerInset = dp(2.0f)
            innerRimRect.set(innerInset, innerInset, width - innerInset, height - innerInset)
            cornerGlowPaint.alpha = (focusVis * 255f).toInt().coerceIn(0, 255)
            prismRimPaint.alpha = (focusVis * 255f).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(innerRimRect, (r - innerInset).coerceAtLeast(2f), (r - innerInset).coerceAtLeast(2f), cornerGlowPaint)
            canvas.drawRoundRect(boundsRect, r, r, prismRimPaint)
        }

        canvas.restoreToCount(saveCount)
    }

    private fun blendColor(c1: Int, c2: Int, t: Float): Int {
        if (t <= 0.01f) return c1
        if (t >= 0.99f) return c2
        val inv = 1f - t
        val a = (Color.alpha(c1) * inv + Color.alpha(c2) * t).toInt()
        val r = (Color.red(c1) * inv + Color.red(c2) * t).toInt()
        val g = (Color.green(c1) * inv + Color.green(c2) * t).toInt()
        val b = (Color.blue(c1) * inv + Color.blue(c2) * t).toInt()
        return Color.argb(a, r, g, b)
    }

    private fun withAlpha(@ColorInt color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
