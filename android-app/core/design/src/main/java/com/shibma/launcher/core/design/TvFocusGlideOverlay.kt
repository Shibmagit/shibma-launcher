package com.shibma.launcher.core.design

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import android.widget.EditText
import android.widget.ScrollView
import androidx.annotation.ColorInt

/**
 * Zero-RAM Apple TV-style floating selection lens overlay.
 *
 * Smoothly glides and morphs bounds between ANY two focused UI elements (top nav tabs,
 * Top Shelf app tiles, grid cards, sliders, or side drawer action cards) using ~1 KB of memory
 * and pure Canvas geometry—zero offscreen shadow bitmaps.
 */
class TvFocusGlideOverlay @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var tokens: ThemeTokens = ThemeEngine.resolve()
    private var glideEnabled = true

    private val currentRect = RectF()
    private val fromRect = RectF()
    private val targetRect = RectF()
    private var currentCornerPx = 0f
    private var fromCornerPx = 0f
    private var targetCornerPx = 0f
    private var hasSelection = false
    private var travelProgress = 1f

    private var trackedView: View? = null
    private var glideAnimator: ValueAnimator? = null
    private val easeOut = PathInterpolator(0.20f, 1f, 0.34f, 1f)

    private val outerHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val lensRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rootLoc = IntArray(2)
    private val targetLoc = IntArray(2)

    private val focusListener = ViewTreeObserver.OnGlobalFocusChangeListener { _, newFocus ->
        onGlobalFocusChanged(newFocus)
    }
    private val scrollListener = ViewTreeObserver.OnScrollChangedListener {
        syncTrackedBoundsImmediately()
    }
    private val layoutListener = ViewTreeObserver.OnGlobalLayoutListener {
        syncTrackedBoundsImmediately()
    }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun applyTheme(newTokens: ThemeTokens, enableGlide: Boolean = true) {
        tokens = newTokens
        glideEnabled = enableGlide && !newTokens.reduceMotion && newTokens.animationSpeed > 0f
        rebuildPaints()
        invalidate()
    }

    private fun rebuildPaints() {
        outerHaloPaint.strokeWidth = dp(7.5f)
        lensRimPaint.strokeWidth = dp(1.9f)
        updateRimGradient()
    }

    private fun updateRimGradient() {
        if (currentRect.width() <= 1f || currentRect.height() <= 1f) return
        val boost = if (travelProgress < 0.99f) 245 else 210
        lensRimPaint.shader = LinearGradient(
            currentRect.left,
            currentRect.top,
            currentRect.right,
            currentRect.bottom,
            intArrayOf(
                Color.argb(boost, 255, 255, 255),
                withAlpha(tokens.accentColor, 205),
                withAlpha(tokens.secondaryAccentColor, 185),
                Color.argb(235, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.34f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalFocusChangeListener(focusListener)
        viewTreeObserver.addOnScrollChangedListener(scrollListener)
        viewTreeObserver.addOnGlobalLayoutListener(layoutListener)
        post {
            val focused = rootView?.findFocus()
            if (focused != null) onGlobalFocusChanged(focused)
        }
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnGlobalFocusChangeListener(focusListener)
        viewTreeObserver.removeOnScrollChangedListener(scrollListener)
        viewTreeObserver.removeOnGlobalLayoutListener(layoutListener)
        glideAnimator?.cancel()
        glideAnimator = null
        trackedView = null
        super.onDetachedFromWindow()
    }

    private fun isEligibleFocusTarget(v: View?): Boolean {
        if (v == null || !v.isShown || v.width <= 0 || v.height <= 0) return false
        if (v is EditText || v is ScrollView) return false
        // Skip oversized containers (> 82% of viewport width AND > 70% height)
        if (width > 0 && height > 0 && v.width > width * 0.85f && v.height > height * 0.72f) return false
        return v is LiquidGlassCardView || v.parent is GlassSegmentedNavBar || (v.isFocusable && v !is ViewGroup)
    }

    private fun onGlobalFocusChanged(newFocus: View?) {
        if (!glideEnabled || !isEligibleFocusTarget(newFocus)) {
            if (!isEligibleFocusTarget(newFocus)) {
                trackedView = null
                if (hasSelection) {
                    hasSelection = false
                    invalidate()
                }
            }
            return
        }
        val target = newFocus ?: return
        trackedView = target

        val dest = RectF()
        val destCorner = measureProjectedTargetBounds(target, dest)
        if (dest.isEmpty) return

        if (!hasSelection) {
            currentRect.set(dest)
            currentCornerPx = destCorner
            targetRect.set(dest)
            targetCornerPx = destCorner
            hasSelection = true
            travelProgress = 1f
            updateRimGradient()
            invalidate()
            return
        }

        fromRect.set(currentRect)
        fromCornerPx = currentCornerPx
        targetRect.set(dest)
        targetCornerPx = destCorner

        glideAnimator?.cancel()
        val speed = tokens.animationSpeed.coerceIn(0.6f, 1.8f)
        glideAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (160f / speed).toLong()
            interpolator = easeOut
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                travelProgress = t
                currentRect.set(
                    lerp(fromRect.left, targetRect.left, t),
                    lerp(fromRect.top, targetRect.top, t),
                    lerp(fromRect.right, targetRect.right, t),
                    lerp(fromRect.bottom, targetRect.bottom, t)
                )
                currentCornerPx = lerp(fromCornerPx, targetCornerPx, t)
                updateRimGradient()
                invalidate()
            }
            start()
        }
    }

    private fun syncTrackedBoundsImmediately() {
        val v = trackedView ?: return
        if (!v.isShown || !v.hasFocus() && !v.isFocused) return
        if (glideAnimator?.isRunning == true) {
            // Keep updating destination cleanly if a scroll is occurring mid-glide
            measureProjectedTargetBounds(v, targetRect)
            return
        }
        val dest = RectF()
        val c = measureProjectedTargetBounds(v, dest)
        if (!dest.isEmpty) {
            currentRect.set(dest)
            currentCornerPx = c
            targetRect.set(dest)
            targetCornerPx = c
            updateRimGradient()
            invalidate()
        }
    }

    private fun measureProjectedTargetBounds(v: View, outRect: RectF): Float {
        getLocationInWindow(rootLoc)
        v.getLocationInWindow(targetLoc)
        val rawLeft = (targetLoc[0] - rootLoc[0]).toFloat()
        val rawTop = (targetLoc[1] - rootLoc[1]).toFloat()
        val currentW = v.width * v.scaleX
        val currentH = v.height * v.scaleY
        val desiredScale = when (v) {
            is LiquidGlassCardView -> v.getFocusScaleFactor()
            else -> 1.0f
        }
        val ratio = if (v.scaleX > 0.1f) desiredScale / v.scaleX else 1f
        val projW = currentW * ratio
        val projH = currentH * ratio
        val cx = rawLeft + currentW * 0.5f
        val cy = rawTop + currentH * 0.5f
        val pad = dp(1.5f)
        outRect.set(
            cx - projW * 0.5f - pad,
            cy - projH * 0.5f - pad,
            cx + projW * 0.5f + pad,
            cy + projH * 0.5f + pad
        )
        return when {
            v is LiquidGlassCardView -> v.getResolvedCornerPx() + pad
            v.parent is GlassSegmentedNavBar -> outRect.height() * 0.5f
            else -> dp(tokens.cornerRadiusDp)
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (!glideEnabled || !hasSelection || currentRect.isEmpty) return

        // Soft bloom aura peaking subtly during glide transitions so focus motion feels magnetic
        val moving = travelProgress < 0.99f
        val haloAlpha = if (moving) 92 else 46
        outerHaloPaint.color = withAlpha(tokens.accentColor, (haloAlpha * tokens.glass.fresnelIntensity.coerceIn(0.4f, 1.4f)).toInt().coerceIn(18, 120))
        canvas.drawRoundRect(currentRect, currentCornerPx, currentCornerPx, outerHaloPaint)

        // Crisp floating perimeter specular lens (drawn on edge only -> interior stays 100% unobstructed)
        canvas.drawRoundRect(currentRect, currentCornerPx, currentCornerPx, lensRimPaint)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun withAlpha(@ColorInt color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
