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

    private val trail = ArrayDeque<PointF>(8)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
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
        if (!newConfig.enabled) {
            visibleCursor = false
            trail.clear()
        }
        invalidate()
    }

    fun isPointerVisible(): Boolean = visibleCursor && pointerX >= 0f && pointerY >= 0f

    fun currentPosition(): Pair<Float, Float>? =
        if (pointerX >= 0f && pointerY >= 0f) pointerX to pointerY else null

    fun hideNow() {
        removeCallbacks(hideRunnable)
        visibleCursor = false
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

        when (config.theme) {
            PointerTheme.DOT -> {
                val radius = sizePx * 0.36f
                fillPaint.shader = null
                fillPaint.color = Color.argb(145, 255, 255, 255)
                rimPaint.shader = null
                rimPaint.strokeWidth = 2.2f * d
                rimPaint.color = 0xFF38BDF8.toInt()
                canvas.drawCircle(pointerX, pointerY, radius, fillPaint)
                canvas.drawCircle(pointerX, pointerY, radius, rimPaint)
            }

            PointerTheme.PRISM -> {
                buildArrowPath(pointerX, pointerY, sizePx)
                fillPaint.shader = LinearGradient(
                    pointerX,
                    pointerY,
                    pointerX + sizePx,
                    pointerY + sizePx,
                    intArrayOf(
                        Color.argb(190, 255, 255, 255),
                        Color.argb(120, 56, 189, 248),
                        Color.argb(135, 168, 85, 247)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
                rimPaint.shader = LinearGradient(
                    pointerX,
                    pointerY,
                    pointerX + sizePx,
                    pointerY + sizePx,
                    intArrayOf(Color.WHITE, 0xFF38BDF8.toInt(), 0xFFF43F5E.toInt()),
                    null,
                    Shader.TileMode.CLAMP
                )
                rimPaint.strokeWidth = 1.8f * d
                canvas.drawPath(arrowPath, fillPaint)
                canvas.drawPath(arrowPath, rimPaint)
            }

            PointerTheme.CLASSIC, PointerTheme.CUSTOM -> {
                buildArrowPath(pointerX, pointerY, sizePx)
                fillPaint.shader = null
                fillPaint.color = if (config.theme == PointerTheme.CUSTOM) config.customColor else Color.WHITE
                rimPaint.shader = null
                rimPaint.strokeWidth = 1.6f * d
                rimPaint.color = Color.BLACK
                canvas.drawPath(arrowPath, fillPaint)
                canvas.drawPath(arrowPath, rimPaint)
            }
        }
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
