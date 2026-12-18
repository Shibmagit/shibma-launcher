package com.shibma.launcher.feature.remote

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * Native Canvas air-mouse cursor supporting Classic, Prism (rainbow glass), Dot, and Custom styles.
 * Handles standard Android mouse/hover events and stays dormant until pointer input arrives.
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

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val arrowPath = Path()

    private val hideRunnable = Runnable {
        visibleCursor = false
        invalidate()
    }

    init {
        isFocusable = false
        isClickable = false
    }

    fun updateConfig(newConfig: PointerConfig) {
        config = newConfig
        invalidate()
    }

    fun onGenericPointerMove(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_HOVER_MOVE ||
            event.actionMasked == MotionEvent.ACTION_MOVE
        ) {
            pointerX = event.x
            pointerY = event.y
            wakeCursor()
            return true
        }
        return false
    }

    fun applyInputPacket(packet: CaroInputPacket) {
        if (pointerX < 0f || pointerY < 0f) {
            pointerX = width * 0.5f
            pointerY = height * 0.5f
        }
        pointerX = (pointerX + packet.dx * config.speedScale * config.sensitivity)
            .coerceIn(0f, width.toFloat().coerceAtLeast(1f))
        pointerY = (pointerY + packet.dy * config.speedScale * config.sensitivity)
            .coerceIn(0f, height.toFloat().coerceAtLeast(1f))
        wakeCursor()
    }

    private fun wakeCursor() {
        visibleCursor = true
        removeCallbacks(hideRunnable)
        if (config.autoHideDelayMs > 0L) {
            postDelayed(hideRunnable, config.autoHideDelayMs)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!visibleCursor || pointerX < 0f || pointerY < 0f) return
        val sizePx = config.sizeDp * resources.displayMetrics.density

        when (config.theme) {
            PointerTheme.DOT -> {
                val radius = sizePx * 0.36f
                fillPaint.shader = null
                fillPaint.color = Color.argb(150, 255, 255, 255)
                rimPaint.shader = null
                rimPaint.strokeWidth = 2f * resources.displayMetrics.density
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
                        Color.argb(165, 255, 255, 255),
                        Color.argb(110, 56, 189, 248),
                        Color.argb(120, 168, 85, 247)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
                rimPaint.shader = null
                rimPaint.strokeWidth = 1.6f * resources.displayMetrics.density
                rimPaint.color = Color.WHITE
                canvas.drawPath(arrowPath, fillPaint)
                canvas.drawPath(arrowPath, rimPaint)
            }

            PointerTheme.CLASSIC, PointerTheme.CUSTOM -> {
                buildArrowPath(pointerX, pointerY, sizePx)
                fillPaint.shader = null
                fillPaint.color = if (config.theme == PointerTheme.CUSTOM) config.customColor else Color.WHITE
                rimPaint.shader = null
                rimPaint.strokeWidth = 1.5f * resources.displayMetrics.density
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
