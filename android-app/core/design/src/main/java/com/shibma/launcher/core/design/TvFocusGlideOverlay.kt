package com.shibma.launcher.core.design

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import android.widget.EditText
import android.widget.ScrollView
import androidx.annotation.ColorInt

/**
 * Restrained Zero-RAM Apple tvOS gliding halo overlay.
 *
 * Smoothly glides a soft feathered focus glow between focused tiles, capsule tabs, and menu items
 * (~1 KB RAM, zero shadow bitmaps, skips non-interactive full-width wrapper panels).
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
    private val softRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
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
        outerHaloPaint.strokeWidth = dp(8.0f)
        softRimPaint.strokeWidth = dp(1.25f)
        invalidate()
    }

    /**
     * Synchronizes halo bounds immediately (e.g. during drawer slide animations so the
     * selection halo tracks moving targets smoothly without lagging behind).
     */
    fun syncNow() {
        val currentFocus = rootView?.findFocus()
        if (currentFocus != trackedView) {
            onGlobalFocusChanged(currentFocus)
            return
        }
        val v = trackedView ?: return
        if (!v.isShown) return
        val dest = RectF()
        val c = measureProjectedTargetBounds(v, dest)
        if (!dest.isEmpty) {
            glideAnimator?.cancel()
            currentRect.set(dest)
            currentCornerPx = c
            targetRect.set(dest)
            targetCornerPx = c
            hasSelection = true
            travelProgress = 1f
            invalidate()
        }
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
        // Skip oversized wrapper panels so only crisp cards, tabs & action rows receive selection glow
        if (width > 0 && v.width > width * 0.72f) return false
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
            duration = (155f / speed).toLong()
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
                invalidate()
            }
            start()
        }
    }

    private fun syncTrackedBoundsImmediately() {
        val v = trackedView ?: return
        if (!v.isShown || (!v.hasFocus() && !v.isFocused)) return
        if (glideAnimator?.isRunning == true) {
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
        val desiredScale = if (v is LiquidGlassCardView) v.getFocusScaleFactor() else 1.0f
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

        val moving = travelProgress < 0.99f
        val haloAlpha = if (moving) 58 else 26
        val rimAlpha = if (moving) 165 else 95
        outerHaloPaint.color = withAlpha(tokens.accentColor, haloAlpha)
        softRimPaint.color = Color.argb(rimAlpha, 255, 255, 255)
        canvas.drawRoundRect(currentRect, currentCornerPx, currentCornerPx, outerHaloPaint)
        if (moving) {
            canvas.drawRoundRect(currentRect, currentCornerPx, currentCornerPx, softRimPaint)
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun withAlpha(@ColorInt color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
