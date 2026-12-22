package com.shibma.launcher.core.design

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Build
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import androidx.annotation.ColorInt

/**
 * Apple tvOS / iOS 26 Optical Liquid Glass container:
 * - Hardware sub-pixel anti-aliased squircle clipping via ViewOutlineProvider + clipToOutline
 *   (razor-sharp corners & native hardware drop shadows on API 24–36, zero blurry clipPath artifacts)
 * - Real optional frosted backdrop texture via RealGlassBackdropEngine (RenderScript + 1.42x vibrancy on API 24–30,
 *   RenderEffect / AGSL RuntimeShader on API 31–36)
 * - Authentic Apple two-lobe 135° directional specular catchlight rim & subtle internal wall bounce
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
    private var highlightOnChildFocus = false
    private var interactiveGlass = true
    private var glassChromeVisible = true
    private var bodyAlphaOverride: Int? = null
    private var customFocusScale = 1.06f

    private var backdropSource: View? = null
    private var frostedBackdropBitmap: Bitmap? = null
    private var ownsFrostedBitmap = true

    private var focusProgress: Float = 0f
    private var sweepPhase: Float = -0.5f
    private var isPressedDown = false
    private var isPointerHovered = false
    private var longClickTriggered = false
    var onHoverChangedListener: ((Boolean) -> Unit)? = null

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val tintOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val curvedDomePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val topLipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val restRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val innerRecessPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val innerBevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val cornerCausticWarmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cornerCausticCoolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val specularFocusRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sweepMatrix = Matrix()
    private var cachedSweepShader: LinearGradient? = null
    private var cachedSweepBandW = 1f

    private val boundsRect = RectF()
    private val lipRect = RectF()
    private val recessRect = RectF()
    private val bevelRect = RectF()
    private val sweepBandRect = RectF()

    private var animateFocus = true
    private var focusAnimator: ValueAnimator? = null
    private var streakAnimator: ValueAnimator? = null

    private val springOvershoot = OvershootInterpolator(1.18f)
    private val easeOutCubic = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private val releaseEase = DecelerateInterpolator(1.5f)

    init {
        setWillNotDraw(false)
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                if (view.width > 0 && view.height > 0) {
                    outline.setRoundRect(0, 0, view.width, view.height, resolvedCornerPx())
                }
            }
        }
    }

    fun applyTheme(newTokens: ThemeTokens, lowRamMode: Boolean = false) {
        tokens = newTokens
        animateFocus = !newTokens.reduceMotion && newTokens.animationSpeed > 0f
        rebuildShaders(width, height)
        if (!isActivelyFocused()) {
            focusProgress = 0f
            scaleX = 1f
            scaleY = 1f
            translationY = 0f
            rotationX = 0f
            rotationY = 0f
        }
        if (backdropSource != null) {
            post { refreshBackdropBlur() }
        }
        invalidateOutline()
        invalidate()
    }

    fun setBackdropSource(source: View?) {
        backdropSource = source
        if (source != null) {
            post { refreshBackdropBlur() }
        } else {
            if (ownsFrostedBitmap) frostedBackdropBitmap?.recycle()
            frostedBackdropBitmap = null
            ownsFrostedBitmap = true
        }
    }

    /**
     * Attaches an already-blurred backdrop bitmap (e.g., cropped directly from a drawer's full-screen
     * frosted scrim) for instant real Liquid Glass with zero extra RenderScript blur passes.
     */
    fun setPrecomputedFrostedBitmap(bmp: Bitmap?, takeOwnership: Boolean = true) {
        if (ownsFrostedBitmap && frostedBackdropBitmap !== bmp) {
            frostedBackdropBitmap?.recycle()
        }
        frostedBackdropBitmap = bmp
        ownsFrostedBitmap = takeOwnership
        invalidate()
    }

    fun setInteractiveGlass(interactive: Boolean) {
        interactiveGlass = interactive
        if (!interactive) {
            focusAnimator?.cancel()
            focusAnimator = null
            stopStreakAnimator()
            isPointerHovered = false
            focusProgress = 0f
            scaleX = 1f
            scaleY = 1f
            translationY = 0f
            rotationX = 0f
            rotationY = 0f
            invalidate()
        }
    }

    fun isInteractiveGlass(): Boolean = interactiveGlass

    fun setGlassBodyAlpha(alpha: Int?) {
        bodyAlphaOverride = alpha?.coerceIn(0, 255)
        invalidate()
    }

    fun setGlassChromeVisible(visible: Boolean) {
        if (glassChromeVisible == visible) return
        glassChromeVisible = visible
        clipToOutline = visible
        setWillNotDraw(!visible)
        invalidate()
    }

    fun refreshBackdropBlur() {
        val src = backdropSource ?: return
        if (width <= 0 || height <= 0 || tokens.reduceMotion) return
        val prev = if (ownsFrostedBitmap) frostedBackdropBitmap else null
        val blurred = RealGlassBackdropEngine.captureFrostedRegion(
            context = context,
            source = src,
            target = this,
            radius = tokens.glass.blurRadiusDp.coerceIn(10f, 22f),
            reuseBitmap = prev
        )
        if (blurred != null) {
            frostedBackdropBitmap = blurred
            ownsFrostedBitmap = true
            invalidate()
        }
    }

    fun setCornerRadiusDp(radiusDp: Float) {
        explicitCornerDp = radiusDp
        invalidateOutline()
        invalidate()
    }

    fun getResolvedCornerPx(): Float = resolvedCornerPx()

    fun setFocusScaleFactor(scale: Float) {
        customFocusScale = scale.coerceIn(1.0f, 1.12f)
    }

    fun getFocusScaleFactor(): Float = if (!animateFocus) 1.0f else customFocusScale

    fun setHighlightOnChildFocus(enabled: Boolean) {
        highlightOnChildFocus = enabled
    }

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

    private fun isActivelyFocused(): Boolean =
        isFocused || (highlightOnChildFocus && hasFocus())

    private fun isVisuallyHighlighted(): Boolean =
        isActivelyFocused() || isPointerHovered

    fun isPointerHovered(): Boolean = isPointerHovered

    fun setPointerHovered(hovered: Boolean) {
        if (!interactiveGlass || isPointerHovered == hovered) return
        isPointerHovered = hovered
        onHoverChangedListener?.invoke(hovered)
        updateInteractionVisuals()
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        if (interactiveGlass && (isClickable || isFocusable)) {
            when (event.actionMasked) {
                MotionEvent.ACTION_HOVER_ENTER -> setPointerHovered(true)
                MotionEvent.ACTION_HOVER_EXIT -> setPointerHovered(false)
            }
        }
        return super.onHoverEvent(event)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShaders(w, h)
        invalidateOutline()
        if (backdropSource != null) {
            post { refreshBackdropBlur() }
        }
    }

    override fun onDetachedFromWindow() {
        focusAnimator?.cancel()
        focusAnimator = null
        stopStreakAnimator()
        if (ownsFrostedBitmap) frostedBackdropBitmap?.recycle()
        frostedBackdropBitmap = null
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
        updateInteractionVisuals()
    }

    private fun updateInteractionVisuals() {
        if (!interactiveGlass) return
        val highlightedNow = isVisuallyHighlighted()
        elevation = if (highlightedNow) dp(16f) else dp(3f)

        val targetFocus = if (highlightedNow) 1f else 0f
        if (animateFocus) {
            animateFocusProgressTo(targetFocus)
            applyTransformForState(highlightedNow, isPressedDown)
            if (highlightedNow) {
                triggerSpecularGlint(continuous = false)
            } else {
                stopStreakAnimator()
            }
        } else {
            focusProgress = targetFocus
            scaleX = if (highlightedNow) 1.04f else 1.0f
            scaleY = if (highlightedNow) 1.04f else 1.0f
            translationY = 0f
            stopStreakAnimator()
            invalidate()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            if (event?.repeatCount == 0) {
                longClickTriggered = false
            }
            if (isLongClickable && event != null && event.repeatCount >= 4 && !longClickTriggered) {
                longClickTriggered = true
                isPressedDown = false
                applyTransformForState(isVisuallyHighlighted(), false)
                performLongClick()
                return true
            }
            if (animateFocus && isClickable && !isPressedDown) {
                isPressedDown = true
                applyTransformForState(isVisuallyHighlighted(), true)
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            if (isPressedDown) {
                isPressedDown = false
                applyTransformForState(isVisuallyHighlighted(), false)
                triggerSpecularGlint(continuous = false)
            }
            if (longClickTriggered) {
                longClickTriggered = false
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (animateFocus && isClickable) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isPressedDown = true
                    applyTransformForState(isVisuallyHighlighted(), true)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (isPressedDown) {
                        isPressedDown = false
                        applyTransformForState(isVisuallyHighlighted(), false)
                    }
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private fun applyTransformForState(focusedNow: Boolean, pressedNow: Boolean) {
        if (!animateFocus || (!isFocusable && !isClickable)) return
        val speed = tokens.animationSpeed.coerceIn(0.6f, 1.8f)
        val targetScale = when {
            pressedNow -> 0.962f
            focusedNow -> customFocusScale
            else -> 1.0f
        }
        val targetLiftY = when {
            pressedNow -> dp(0.5f)
            focusedNow && tokens.parallaxTilt && customFocusScale >= 1.04f -> -dp(2.5f)
            else -> 0f
        }
        val allowTilt = tokens.tilt3DEnabled && !tokens.lowRamMode && tokens.parallaxTilt && customFocusScale >= 1.04f
        val targetRotX = if (allowTilt && focusedNow && !pressedNow) 2.2f else 0f
        val targetRotY = if (allowTilt && focusedNow && !pressedNow) -2.2f else 0f
        if (allowTilt) {
            cameraDistance = resources.displayMetrics.density * 5200f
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
            .rotationX(targetRotX)
            .rotationY(targetRotY)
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
            duration = (160f / speed).toLong()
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
        streakAnimator = ValueAnimator.ofFloat(-0.35f, 1.35f).apply {
            if (continuous) {
                duration = (2400f / g.highlightSpeed.coerceIn(0.35f, 2f)).toLong()
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
            } else {
                duration = 390L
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
                    withAlpha(brandTint, if (tokens.isDark) 78 else 46),
                    withAlpha(tokens.secondaryAccentColor, if (tokens.isDark) 34 else 20),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            tintOverlayPaint.shader = null
        }

        // Convex Liquid Glass top-left dome reflection (clearly visible at rest on tiles & panels)
        val domeRadius = (w.coerceAtLeast(h) * 0.85f).coerceAtLeast(dp(28f))
        val domeAlpha = (54 * g.reflectionIntensity * g.refractionIntensity.coerceIn(0.55f, 1.35f)).toInt().coerceIn(22, 92)
        curvedDomePaint.shader = RadialGradient(
            w * 0.20f,
            -h * 0.14f,
            domeRadius,
            intArrayOf(
                Color.argb(domeAlpha, 255, 255, 255),
                Color.argb((domeAlpha * 0.30f).toInt(), 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        // Subtle curved top specular lip so icon tiles & panels read unmistakably as curved optical glass
        val lipHeight = (h * 0.34f).coerceAtLeast(dp(12f))
        topLipPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            lipHeight,
            intArrayOf(
                Color.argb(if (tokens.isDark) 42 else 110, 255, 255, 255),
                Color.argb(if (tokens.isDark) 10 else 28, 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        // Crisp 0.95 dp directional Liquid Glass rim at rest (bright -135 top-left, soft cyan corner bounce)
        restRimPaint.strokeWidth = dp(0.95f) * g.glassThickness.coerceIn(0.85f, 1.25f)
        val baseRimA = if (tokens.isDark) 48 else 92
        val bottomBounceA = if (tokens.isDark) 138 else 215
        val keylightA = if (tokens.isDark) 182 else 245
        val subtlePrism = if (g.chromaticDispersion >= 0.3f) withAlpha(0xFF67E8F9.toInt(), if (tokens.isDark) 110 else 140) else Color.argb(baseRimA, 255, 255, 255)
        restRimPaint.shader = SweepGradient(
            w * 0.5f,
            h * 0.5f,
            intArrayOf(
                Color.argb(baseRimA, 255, 255, 255),
                Color.argb(bottomBounceA, 255, 255, 255), // +45 bottom-right internal bounce
                subtlePrism,
                Color.argb(baseRimA, 255, 255, 255),
                Color.argb(keylightA, 255, 255, 255), // -135 top-left specular keylight
                Color.argb((baseRimA * 1.3f).toInt().coerceAtMost(255), 255, 255, 255),
                Color.argb(baseRimA, 255, 255, 255)
            ),
            null
        )

        // Subtle optical corner caustics (API 24+ warm top-left & cool bottom-right spectral refraction glow)
        val causticR = (w.coerceAtMost(h) * 0.72f).coerceAtLeast(dp(20f))
        val causticA = (36 * g.cornerIllumination * g.chromaticDispersion.coerceIn(0.2f, 1.4f)).toInt().coerceIn(0, 68)
        cornerCausticWarmPaint.shader = RadialGradient(
            dp(4f),
            dp(4f),
            causticR,
            intArrayOf(Color.argb(causticA, 255, 198, 224), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP
        )
        cornerCausticCoolPaint.shader = RadialGradient(
            w - dp(4f),
            h - dp(4f),
            causticR,
            intArrayOf(withAlpha(0xFF38BDF8.toInt(), causticA), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP
        )

        // Sub-surface dark recess hairline + faint inner specular bevel for optical depth
        innerRecessPaint.strokeWidth = dp(0.75f)
        innerRecessPaint.color = Color.argb(if (tokens.isDark) 48 else 22, 0, 0, 0)
        innerBevelPaint.strokeWidth = dp(0.65f)
        innerBevelPaint.color = Color.argb(if (tokens.isDark) 34 else 90, 255, 255, 255)

        // Cached zero-allocation specular glint gradient shifted by Matrix during animation
        cachedSweepBandW = (w * 0.28f).coerceAtLeast(dp(28f))
        cachedSweepShader = LinearGradient(
            -cachedSweepBandW,
            0f,
            cachedSweepBandW,
            h.toFloat(),
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb((74 * g.reflectionIntensity).toInt().coerceIn(0, 145), 255, 255, 255),
                Color.TRANSPARENT
            ),
            null,
            Shader.TileMode.CLAMP
        )
        sweepPaint.shader = cachedSweepShader

        // Focused Apple two-lobe specular catchlight + gentle dispersion
        val edgeBright = (230 * g.edgeBrightness).toInt().coerceIn(85, 255)
        val prismSoft = if (g.chromaticDispersion >= 0.45f) 90 else 0
        val pureWhite = Color.argb(edgeBright, 255, 255, 255)
        val accentEdge = withAlpha(primaryAccent, (edgeBright * 0.55f).toInt())
        val warmBounce = Color.argb((edgeBright * 0.85f).toInt(), 248, 250, 255)
        val sideNeutral = Color.argb(if (prismSoft > 0) 76 else 52, 230, 240, 255)
        val prismCorner = if (prismSoft > 0) withAlpha(0xFF38BDF8.toInt(), (edgeBright * 0.65f).toInt()) else sideNeutral

        specularFocusRimPaint.shader = SweepGradient(
            w * 0.5f,
            h * 0.5f,
            intArrayOf(
                sideNeutral,
                warmBounce,
                prismCorner,
                sideNeutral,
                pureWhite,
                accentEdge,
                sideNeutral
            ),
            null
        )
        specularFocusRimPaint.strokeWidth = dp(tokens.focusBorderWidthDp.coerceIn(1.2f, 2.6f))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!tokens.lowRamMode && tokens.glass.profile == GlassProfile.ADVANCED_GPU && !isClickable) {
                val re = AgslLiquidLensShader.createLensRenderEffect(
                    w = w.toFloat(),
                    h = h.toFloat(),
                    cornerPx = resolvedCornerPx(),
                    bevelPx = dp(18f),
                    refractPx = dp(12f) * g.refractionIntensity.coerceIn(0.3f, 1.5f),
                    dispersion = (g.chromaticDispersion * 0.14f).coerceIn(0f, 0.25f),
                    specStrength = g.edgeBrightness.coerceIn(0.3f, 1.2f)
                )
                setRenderEffect(re)
            } else {
                setRenderEffect(null)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (!glassChromeVisible || width <= 0 || height <= 0) {
            super.onDraw(canvas)
            return
        }
        val r = resolvedCornerPx()
        boundsRect.set(0f, 0f, width.toFloat(), height.toFloat())

        val blurred = frostedBackdropBitmap
        if (blurred != null && !blurred.isRecycled) {
            RealGlassBackdropEngine.drawBlurredTexture(canvas, blurred, width, height, alpha = 230)
        }

        val rawBody = blendColor(tokens.surfaceColor, tokens.focusedSurfaceColor, focusProgress)
        bodyPaint.color = bodyAlphaOverride?.let { withAlpha(rawBody, it) } ?: rawBody
        canvas.drawRoundRect(boundsRect, r, r, bodyPaint)
        if (tintOverlayPaint.shader != null) {
            canvas.drawRoundRect(boundsRect, r, r, tintOverlayPaint)
        }
        super.onDraw(canvas)
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (!glassChromeVisible || width <= 0 || height <= 0) {
            super.dispatchDraw(canvas)
            return
        }
        val r = resolvedCornerPx()
        val rimHalf = dp(0.65f)
        boundsRect.set(rimHalf, rimHalf, width - rimHalf, height - rimHalf)

        // Children render first cleanly clipped by hardware ViewOutlineProvider (clipToOutline = true)
        super.dispatchDraw(canvas)

        // Convex glass top-left dome reflection + subtle upper specular lip + corner caustics
        canvas.drawRoundRect(boundsRect, r, r, curvedDomePaint)
        if (tokens.glass.chromaticDispersion > 0.15f && tokens.glass.cornerIllumination > 0.1f) {
            canvas.drawRoundRect(boundsRect, r, r, cornerCausticWarmPaint)
            canvas.drawRoundRect(boundsRect, r, r, cornerCausticCoolPaint)
        }
        lipRect.set(rimHalf, rimHalf, width - rimHalf, (height * 0.34f).coerceAtLeast(dp(12f)))
        canvas.drawRoundRect(lipRect, r, r, topLipPaint)

        // Crisp focus/click arrival glint using cached shader + Matrix (zero per-frame allocations)
        val shader = cachedSweepShader
        if (shader != null && sweepPhase > -0.35f && sweepPhase < 1.35f && streakAnimator != null) {
            val streakX = width * sweepPhase
            sweepMatrix.setTranslate(streakX, 0f)
            shader.setLocalMatrix(sweepMatrix)
            sweepBandRect.set(streakX - cachedSweepBandW, 0f, streakX + cachedSweepBandW, height.toFloat())
            canvas.drawRect(sweepBandRect, sweepPaint)
        }

        // Sub-surface dark recess hairline + faint inner specular bevel
        val recessInset = dp(1.3f)
        recessRect.set(recessInset, recessInset, width - recessInset, height - recessInset)
        canvas.drawRoundRect(recessRect, (r - recessInset).coerceAtLeast(2f), (r - recessInset).coerceAtLeast(2f), innerRecessPaint)
        val bevelInset = dp(2.0f)
        bevelRect.set(bevelInset, bevelInset, width - bevelInset, height - bevelInset)
        canvas.drawRoundRect(bevelRect, (r - bevelInset).coerceAtLeast(2f), (r - bevelInset).coerceAtLeast(2f), innerBevelPaint)

        // Smooth transition from calm directional hairline -> crisp Apple specular catchlight
        val focusVis = if (alwaysShowPrismaticRim) focusProgress.coerceAtLeast(0.55f) else focusProgress
        if (focusVis < 0.99f) {
            restRimPaint.alpha = ((1f - focusVis * 0.85f) * 255f).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(boundsRect, r, r, restRimPaint)
        }
        if (focusVis > 0.02f) {
            specularFocusRimPaint.alpha = (focusVis * 255f).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(boundsRect, r, r, specularFocusRimPaint)
        }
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
