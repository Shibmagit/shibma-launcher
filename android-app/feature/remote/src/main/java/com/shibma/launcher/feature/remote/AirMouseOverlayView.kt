package com.shibma.launcher.feature.remote

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/**
 * Native Canvas air-mouse cursor supporting Classic, Prism (rainbow glass), Dot, and Custom styles.
 * Supports non-linear cursor acceleration, optional trail dots, auto-hide timeout,
 * and coexistence with standard D-pad focus navigation.
 */
class AirMouseOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var config = PointerConfig()
    private var pointerX = -1f
    private var pointerY = -1f
    private var visibleCursor = false
    private var dragging = false
    private var cachedShaderSizePx = -1f
    private var cachedPrismFill: Shader? = null
    private var cachedPrismRim: Shader? = null

    private val trail = ArrayDeque<PointF>(8)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dragRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val arrowPath = Path()

    private val hideRunnable = Runnable {
        visibleCursor = false
        trail.clear()
        invalidate()
    }

    init {
        isFocusable = false
        isClickable = false
    }

    fun updateConfig(newConfig: PointerConfig) {
        config = newConfig
        cachedShaderSizePx = -1f
        if (!newConfig.enabled) {
            visibleCursor = false
            dragging = false
            trail.clear()
        }
        invalidate()
    }

    fun isDragging(): Boolean = dragging

    fun setDragging(active: Boolean) {
        if (dragging == active) return
        dragging = active
        invalidate()
    }

    fun isPointerVisible(): Boolean = visibleCursor && pointerX >= 0f && pointerY >= 0f

    fun currentPosition(): Pair<Float, Float>? =
        if (pointerX >= 0f && pointerY >= 0f) pointerX to pointerY else null

    fun hideNow() {
        removeCallbacks(hideRunnable)
        visibleCursor = false
        dragging = false
        trail.clear()
        invalidate()
    }

    fun onGenericPointerMove(event: MotionEvent): Boolean {
        if (!config.enabled) return false
        if (event.actionMasked == MotionEvent.ACTION_HOVER_MOVE ||
            event.actionMasked == MotionEvent.ACTION_MOVE
        ) {
            moveTo(event.x, event.y)
            return true
        }
        return false
    }

    fun applyInputPacket(packet: CaroInputPacket): Pair<Float, Float>? {
        if (!config.enabled) return null
        if (pointerX < 0f || pointerY < 0f) {
            pointerX = (width * 0.5f).coerceAtLeast(1f)
            pointerY = (height * 0.5f).coerceAtLeast(1f)
        }
        val rawMag = hypot(packet.dx, packet.dy)
        val accelGain = if (config.acceleration) (1.0f + (rawMag / 16f).coerceAtMost(1.8f)) else 1.0f
        val mult = config.speedScale * config.sensitivity * accelGain
        moveTo(
            (pointerX + packet.dx * mult).coerceIn(0f, width.toFloat().coerceAtLeast(1f)),
            (pointerY + packet.dy * mult).coerceIn(0f, height.toFloat().coerceAtLeast(1f))
        )
        return pointerX to pointerY
    }

    private fun moveTo(nx: Float, ny: Float) {
        if (config.trailEnabled && visibleCursor) {
            if (trail.size >= 7) trail.removeFirst()
            trail.addLast(PointF(pointerX, pointerY))
        }
        pointerX = nx
        pointerY = ny
        visibleCursor = true
        removeCallbacks(hideRunnable)
        if (config.autoHideDelayMs > 0L) {
            postDelayed(hideRunnable, config.autoHideDelayMs)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!visibleCursor || !config.enabled || pointerX < 0f || pointerY < 0f) return
        val d = resources.displayMetrics.density
        val sizePx = config.sizeDp * d

        if (config.trailEnabled && trail.isNotEmpty()) {
            val baseRadius = 3.2f * d
            trail.forEachIndexed { idx, pt ->
                val frac = (idx + 1f) / (trail.size + 1f)
                trailPaint.color = Color.argb((88 * frac).toInt(), 56, 189, 248)
                canvas.drawCircle(pt.x, pt.y, baseRadius * frac, trailPaint)
            }
        }

        if (dragging) {
            dragRingPaint.color = Color.argb(190, 56, 189, 248)
            dragRingPaint.strokeWidth = 2.2f * d
            canvas.drawCircle(pointerX, pointerY, sizePx * 0.42f, dragRingPaint)
            dragRingPaint.color = Color.argb(140, 255, 255, 255)
            dragRingPaint.strokeWidth = 1.2f * d
            canvas.drawCircle(pointerX, pointerY, sizePx * 0.25f, dragRingPaint)
        }

        when (config.theme) {
            PointerTheme.DOT -> {
                val radius = sizePx * 0.36f
                fillPaint.shader = null
                fillPaint.color = Color.argb(145, 255, 255, 255)
                rimPaint.shader = null
                rimPaint.strokeWidth = 2.2f * d
                rimPaint.color = if (dragging) 0xFF4ADE80.toInt() else 0xFF38BDF8.toInt()
                canvas.drawCircle(pointerX, pointerY, radius, fillPaint)
                canvas.drawCircle(pointerX, pointerY, radius, rimPaint)
            }

            PointerTheme.PRISM -> {
                ensurePrismShaders(sizePx)
                buildArrowPath(0f, 0f, sizePx)
                fillPaint.shader = cachedPrismFill
                rimPaint.shader = cachedPrismRim
                rimPaint.strokeWidth = (if (dragging) 2.3f else 1.8f) * d
                canvas.save()
                canvas.translate(pointerX, pointerY)
                canvas.drawPath(arrowPath, fillPaint)
                canvas.drawPath(arrowPath, rimPaint)
                canvas.restore()
            }

            PointerTheme.CLASSIC, PointerTheme.CUSTOM -> {
                buildArrowPath(pointerX, pointerY, sizePx)
                fillPaint.shader = null
                fillPaint.color = if (config.theme == PointerTheme.CUSTOM) config.customColor else Color.WHITE
                rimPaint.shader = null
                rimPaint.strokeWidth = 1.6f * d
                rimPaint.color = if (dragging) 0xFF38BDF8.toInt() else Color.BLACK
                canvas.drawPath(arrowPath, fillPaint)
                canvas.drawPath(arrowPath, rimPaint)
            }
        }
    }

    private fun ensurePrismShaders(sizePx: Float) {
        if (kotlin.math.abs(cachedShaderSizePx - sizePx) < 0.5f && cachedPrismFill != null && cachedPrismRim != null) {
            return
        }
        cachedShaderSizePx = sizePx
        cachedPrismFill = LinearGradient(
            0f,
            0f,
            sizePx,
            sizePx,
            intArrayOf(
                Color.argb(195, 255, 255, 255),
                Color.argb(128, 56, 189, 248),
                Color.argb(140, 168, 85, 247)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        cachedPrismRim = LinearGradient(
            0f,
            0f,
            sizePx,
            sizePx,
            intArrayOf(Color.WHITE, 0xFF38BDF8.toInt(), 0xFFF43F5E.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
    }

    private fun buildArrowPath(x: Float, y: Float, size: Float) {
        arrowPath.reset()
        arrowPath.moveTo(x, y)
        arrowPath.lineTo(x, y + size)
        arrowPath.lineTo(x + size * 0.28f, y + size * 0.72f)
        arrowPath.lineTo(x + size * 0.68f, y + size * 0.72f)
        arrowPath.close()
    }
}
