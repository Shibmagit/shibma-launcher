package com.shibma.launcher.core.design

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.annotation.ColorInt

enum class TvIconKind {
    LIVE_TV,
    SEARCH,
    SORT,
    STUDIO,
    STORE,
    QUICK_SETTINGS,
    DEVICE,
    APPS_GRID,
    FILE_MANAGER,
    PHONE_QR,
    REMOTE,
    SCREENSAVER,
    UPDATE,
    WIFI,
    BLUETOOTH,
    DISPLAY,
    STOCK_HOME,
    STAR,
    LOCK,
    CHECK,
    CHEVRON_RIGHT,
    HOME,
    CONTROL_CENTER,
    VOLUME_UP,
    VOLUME_DOWN,
    MUTE,
    PLAY_PAUSE,
    NEXT,
    BOOST,
    TIMER,
    FOLDER,
    PLUS,
    MOVE_LEFT,
    MOVE_RIGHT,
    INPUTS,
    MIC,
    PROFILE,
    SHADER,
    MUSIC,
    SUN_MOON
}

/**
 * Crisp zero-bitmap geometric vector Drawable icons drawn cleanly at any DPI/720p scale.
 */
class TvVectorDrawable(
    private val kind: TvIconKind,
    @ColorInt private var tintColor: Int
) : Drawable() {

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = tintColor
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = tintColor
    }
    private val path = Path()
    private val rect = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val s = minOf(w, h)
        val ox = b.left + (w - s) * 0.5f
        val oy = b.top + (h - s) * 0.5f
        strokePaint.strokeWidth = (s * 0.085f).coerceAtLeast(1.5f)
        strokePaint.color = tintColor
        fillPaint.color = tintColor

        fun x(p: Float) = ox + s * p
        fun y(p: Float) = oy + s * p

        when (kind) {
            TvIconKind.LIVE_TV -> {
                rect.set(x(0.12f), y(0.24f), x(0.88f), y(0.78f))
                canvas.drawRoundRect(rect, s * 0.1f, s * 0.1f, strokePaint)
                canvas.drawLine(x(0.32f), y(0.88f), x(0.68f), y(0.88f), strokePaint)
                canvas.drawLine(x(0.36f), y(0.12f), x(0.50f), y(0.24f), strokePaint)
                canvas.drawLine(x(0.64f), y(0.12f), x(0.50f), y(0.24f), strokePaint)
                path.reset()
                path.moveTo(x(0.42f), y(0.38f))
                path.lineTo(x(0.64f), y(0.51f))
                path.lineTo(x(0.42f), y(0.64f))
                path.close()
                canvas.drawPath(path, fillPaint)
            }

            TvIconKind.SEARCH -> {
                canvas.drawCircle(x(0.43f), y(0.43f), s * 0.27f, strokePaint)
                canvas.drawLine(x(0.62f), y(0.62f), x(0.86f), y(0.86f), strokePaint)
            }

            TvIconKind.SORT -> {
                canvas.drawLine(x(0.16f), y(0.28f), x(0.84f), y(0.28f), strokePaint)
                canvas.drawLine(x(0.24f), y(0.50f), x(0.76f), y(0.50f), strokePaint)
                canvas.drawLine(x(0.36f), y(0.72f), x(0.64f), y(0.72f), strokePaint)
            }

            TvIconKind.STUDIO -> {
                canvas.drawCircle(x(0.50f), y(0.50f), s * 0.36f, strokePaint)
                canvas.drawCircle(x(0.36f), y(0.40f), s * 0.07f, fillPaint)
                canvas.drawCircle(x(0.58f), y(0.34f), s * 0.07f, fillPaint)
                canvas.drawCircle(x(0.64f), y(0.56f), s * 0.07f, fillPaint)
            }

            TvIconKind.STORE -> {
                rect.set(x(0.18f), y(0.32f), x(0.82f), y(0.86f))
                canvas.drawRoundRect(rect, s * 0.1f, s * 0.1f, strokePaint)
                rect.set(x(0.34f), y(0.14f), x(0.66f), y(0.46f))
                canvas.drawArc(rect, 180f, 180f, false, strokePaint)
            }

            TvIconKind.QUICK_SETTINGS -> {
                canvas.drawLine(x(0.16f), y(0.32f), x(0.84f), y(0.32f), strokePaint)
                canvas.drawCircle(x(0.36f), y(0.32f), s * 0.09f, fillPaint)
                canvas.drawLine(x(0.16f), y(0.68f), x(0.84f), y(0.68f), strokePaint)
                canvas.drawCircle(x(0.64f), y(0.68f), s * 0.09f, fillPaint)
            }

            TvIconKind.DEVICE -> {
                rect.set(x(0.24f), y(0.24f), x(0.76f), y(0.76f))
                canvas.drawRoundRect(rect, s * 0.1f, s * 0.1f, strokePaint)
                rect.set(x(0.38f), y(0.38f), x(0.62f), y(0.62f))
                canvas.drawRoundRect(rect, s * 0.04f, s * 0.04f, fillPaint)
                canvas.drawLine(x(0.38f), y(0.12f), x(0.38f), y(0.24f), strokePaint)
                canvas.drawLine(x(0.62f), y(0.12f), x(0.62f), y(0.24f), strokePaint)
                canvas.drawLine(x(0.38f), y(0.76f), x(0.38f), y(0.88f), strokePaint)
                canvas.drawLine(x(0.62f), y(0.76f), x(0.62f), y(0.88f), strokePaint)
            }

            TvIconKind.APPS_GRID -> {
                val r = s * 0.15f
                rect.set(x(0.16f), y(0.16f), x(0.44f), y(0.44f)); canvas.drawRoundRect(rect, r * 0.4f, r * 0.4f, strokePaint)
                rect.set(x(0.56f), y(0.16f), x(0.84f), y(0.44f)); canvas.drawRoundRect(rect, r * 0.4f, r * 0.4f, strokePaint)
                rect.set(x(0.16f), y(0.56f), x(0.44f), y(0.84f)); canvas.drawRoundRect(rect, r * 0.4f, r * 0.4f, strokePaint)
                rect.set(x(0.56f), y(0.56f), x(0.84f), y(0.84f)); canvas.drawRoundRect(rect, r * 0.4f, r * 0.4f, strokePaint)
            }

            TvIconKind.FILE_MANAGER -> {
                path.reset()
                path.moveTo(x(0.14f), y(0.24f))
                path.lineTo(x(0.42f), y(0.24f))
                path.lineTo(x(0.50f), y(0.34f))
                path.lineTo(x(0.86f), y(0.34f))
                path.lineTo(x(0.86f), y(0.80f))
                path.lineTo(x(0.14f), y(0.80f))
                path.close()
                canvas.drawPath(path, strokePaint)
            }

            TvIconKind.PHONE_QR -> {
                rect.set(x(0.28f), y(0.12f), x(0.72f), y(0.88f))
                canvas.drawRoundRect(rect, s * 0.1f, s * 0.1f, strokePaint)
                canvas.drawCircle(x(0.50f), y(0.75f), s * 0.05f, fillPaint)
            }

            TvIconKind.REMOTE -> {
                rect.set(x(0.32f), y(0.12f), x(0.68f), y(0.88f))
                canvas.drawRoundRect(rect, s * 0.16f, s * 0.16f, strokePaint)
                canvas.drawCircle(x(0.50f), y(0.34f), s * 0.08f, strokePaint)
                canvas.drawCircle(x(0.50f), y(0.58f), s * 0.04f, fillPaint)
            }

            TvIconKind.SCREENSAVER -> {
                canvas.drawCircle(x(0.50f), y(0.50f), s * 0.34f, strokePaint)
                canvas.drawLine(x(0.50f), y(0.50f), x(0.50f), y(0.28f), strokePaint)
                canvas.drawLine(x(0.50f), y(0.50f), x(0.68f), y(0.58f), strokePaint)
            }

            TvIconKind.UPDATE -> {
                canvas.drawLine(x(0.50f), y(0.18f), x(0.50f), y(0.68f), strokePaint)
                canvas.drawLine(x(0.32f), y(0.50f), x(0.50f), y(0.68f), strokePaint)
                canvas.drawLine(x(0.68f), y(0.50f), x(0.50f), y(0.68f), strokePaint)
                canvas.drawLine(x(0.22f), y(0.82f), x(0.78f), y(0.82f), strokePaint)
            }

            TvIconKind.WIFI -> {
                rect.set(x(0.14f), y(0.24f), x(0.86f), y(0.96f))
                canvas.drawArc(rect, 225f, 90f, false, strokePaint)
                rect.set(x(0.28f), y(0.42f), x(0.72f), y(0.86f))
                canvas.drawArc(rect, 225f, 90f, false, strokePaint)
                canvas.drawCircle(x(0.50f), y(0.76f), s * 0.06f, fillPaint)
            }

            TvIconKind.BLUETOOTH -> {
                canvas.drawLine(x(0.48f), y(0.14f), x(0.48f), y(0.86f), strokePaint)
                canvas.drawLine(x(0.48f), y(0.14f), x(0.72f), y(0.32f), strokePaint)
                canvas.drawLine(x(0.72f), y(0.32f), x(0.30f), y(0.66f), strokePaint)
                canvas.drawLine(x(0.48f), y(0.86f), x(0.72f), y(0.68f), strokePaint)
                canvas.drawLine(x(0.72f), y(0.68f), x(0.30f), y(0.34f), strokePaint)
            }

            TvIconKind.DISPLAY -> {
                rect.set(x(0.14f), y(0.20f), x(0.86f), y(0.72f))
                canvas.drawRoundRect(rect, s * 0.08f, s * 0.08f, strokePaint)
                canvas.drawLine(x(0.34f), y(0.84f), x(0.66f), y(0.84f), strokePaint)
                canvas.drawLine(x(0.50f), y(0.72f), x(0.50f), y(0.84f), strokePaint)
            }

            TvIconKind.STOCK_HOME -> {
                path.reset()
                path.moveTo(x(0.16f), y(0.48f))
                path.lineTo(x(0.50f), y(0.18f))
                path.lineTo(x(0.84f), y(0.48f))
                canvas.drawPath(path, strokePaint)
                rect.set(x(0.24f), y(0.46f), x(0.76f), y(0.84f))
                canvas.drawRect(rect, strokePaint)
            }

            TvIconKind.STAR -> {
                path.reset()
                val cx = 0.50f
                val cy = 0.51f
                val outerR = 0.36f
                val innerR = 0.16f
                for (i in 0 until 10) {
                    val angle = Math.toRadians(-90.0 + i * 36.0)
                    val r = if (i % 2 == 0) outerR else innerR
                    val px = x(cx + (kotlin.math.cos(angle) * r).toFloat())
                    val py = y(cy + (kotlin.math.sin(angle) * r).toFloat())
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                canvas.drawPath(path, strokePaint)
            }

            TvIconKind.LOCK -> {
                rect.set(x(0.24f), y(0.44f), x(0.76f), y(0.84f))
                canvas.drawRoundRect(rect, s * 0.1f, s * 0.1f, strokePaint)
                rect.set(x(0.34f), y(0.18f), x(0.66f), y(0.56f))
                canvas.drawArc(rect, 180f, 180f, false, strokePaint)
            }

            TvIconKind.CHECK -> {
                canvas.drawLine(x(0.22f), y(0.54f), x(0.42f), y(0.74f), strokePaint)
                canvas.drawLine(x(0.42f), y(0.74f), x(0.80f), y(0.30f), strokePaint)
            }

            TvIconKind.CHEVRON_RIGHT -> {
                canvas.drawLine(x(0.38f), y(0.24f), x(0.66f), y(0.50f), strokePaint)
                canvas.drawLine(x(0.66f), y(0.50f), x(0.38f), y(0.76f), strokePaint)
            }

            TvIconKind.HOME -> {
                path.reset()
                path.moveTo(x(0.16f), y(0.48f))
                path.lineTo(x(0.50f), y(0.16f))
                path.lineTo(x(0.84f), y(0.48f))
                canvas.drawPath(path, strokePaint)
                rect.set(x(0.24f), y(0.46f), x(0.76f), y(0.84f))
                canvas.drawRoundRect(rect, s * 0.08f, s * 0.08f, strokePaint)
            }

            TvIconKind.CONTROL_CENTER -> {
                rect.set(x(0.14f), y(0.20f), x(0.86f), y(0.44f))
                canvas.drawRoundRect(rect, s * 0.12f, s * 0.12f, strokePaint)
                canvas.drawCircle(x(0.32f), y(0.32f), s * 0.07f, fillPaint)
                rect.set(x(0.14f), y(0.56f), x(0.86f), y(0.80f))
                canvas.drawRoundRect(rect, s * 0.12f, s * 0.12f, strokePaint)
                canvas.drawCircle(x(0.68f), y(0.68f), s * 0.07f, fillPaint)
            }

            TvIconKind.VOLUME_UP -> {
                path.reset()
                path.moveTo(x(0.16f), y(0.40f)); path.lineTo(x(0.32f), y(0.40f))
                path.lineTo(x(0.52f), y(0.22f)); path.lineTo(x(0.52f), y(0.78f))
                path.lineTo(x(0.32f), y(0.60f)); path.lineTo(x(0.16f), y(0.60f)); path.close()
                canvas.drawPath(path, strokePaint)
                rect.set(x(0.46f), y(0.32f), x(0.76f), y(0.68f))
                canvas.drawArc(rect, -52f, 104f, false, strokePaint)
                rect.set(x(0.42f), y(0.20f), x(0.88f), y(0.80f))
                canvas.drawArc(rect, -52f, 104f, false, strokePaint)
            }

            TvIconKind.VOLUME_DOWN -> {
                path.reset()
                path.moveTo(x(0.18f), y(0.40f)); path.lineTo(x(0.34f), y(0.40f))
                path.lineTo(x(0.54f), y(0.22f)); path.lineTo(x(0.54f), y(0.78f))
                path.lineTo(x(0.34f), y(0.60f)); path.lineTo(x(0.18f), y(0.60f)); path.close()
                canvas.drawPath(path, strokePaint)
                rect.set(x(0.50f), y(0.32f), x(0.80f), y(0.68f))
                canvas.drawArc(rect, -48f, 96f, false, strokePaint)
            }

            TvIconKind.MUTE -> {
                path.reset()
                path.moveTo(x(0.16f), y(0.40f)); path.lineTo(x(0.32f), y(0.40f))
                path.lineTo(x(0.50f), y(0.22f)); path.lineTo(x(0.50f), y(0.78f))
                path.lineTo(x(0.32f), y(0.60f)); path.lineTo(x(0.16f), y(0.60f)); path.close()
                canvas.drawPath(path, strokePaint)
                canvas.drawLine(x(0.64f), y(0.36f), x(0.86f), y(0.64f), strokePaint)
                canvas.drawLine(x(0.86f), y(0.36f), x(0.64f), y(0.64f), strokePaint)
            }

            TvIconKind.PLAY_PAUSE -> {
                path.reset()
                path.moveTo(x(0.18f), y(0.26f)); path.lineTo(x(0.48f), y(0.50f)); path.lineTo(x(0.18f), y(0.74f)); path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawLine(x(0.62f), y(0.28f), x(0.62f), y(0.72f), strokePaint)
                canvas.drawLine(x(0.80f), y(0.28f), x(0.80f), y(0.72f), strokePaint)
            }

            TvIconKind.NEXT -> {
                path.reset()
                path.moveTo(x(0.18f), y(0.26f)); path.lineTo(x(0.54f), y(0.50f)); path.lineTo(x(0.18f), y(0.74f)); path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawLine(x(0.62f), y(0.26f), x(0.62f), y(0.74f), strokePaint)
                canvas.drawLine(x(0.80f), y(0.26f), x(0.80f), y(0.74f), strokePaint)
            }

            TvIconKind.BOOST -> {
                path.reset()
                path.moveTo(x(0.56f), y(0.12f))
                path.lineTo(x(0.26f), y(0.54f))
                path.lineTo(x(0.48f), y(0.54f))
                path.lineTo(x(0.42f), y(0.88f))
                path.lineTo(x(0.74f), y(0.44f))
                path.lineTo(x(0.52f), y(0.44f))
                path.close()
                canvas.drawPath(path, fillPaint)
            }

            TvIconKind.TIMER -> {
                canvas.drawLine(x(0.40f), y(0.12f), x(0.60f), y(0.12f), strokePaint)
                canvas.drawCircle(x(0.50f), y(0.56f), s * 0.30f, strokePaint)
                canvas.drawLine(x(0.50f), y(0.56f), x(0.50f), y(0.36f), strokePaint)
                canvas.drawLine(x(0.50f), y(0.56f), x(0.66f), y(0.56f), strokePaint)
            }

            TvIconKind.FOLDER -> {
                path.reset()
                path.moveTo(x(0.14f), y(0.24f))
                path.lineTo(x(0.42f), y(0.24f))
                path.lineTo(x(0.50f), y(0.34f))
                path.lineTo(x(0.86f), y(0.34f))
                path.lineTo(x(0.86f), y(0.80f))
                path.lineTo(x(0.14f), y(0.80f))
                path.close()
                canvas.drawPath(path, strokePaint)
            }

            TvIconKind.PLUS -> {
                canvas.drawLine(x(0.50f), y(0.20f), x(0.50f), y(0.80f), strokePaint)
                canvas.drawLine(x(0.20f), y(0.50f), x(0.80f), y(0.50f), strokePaint)
            }

            TvIconKind.MOVE_LEFT -> {
                canvas.drawLine(x(0.66f), y(0.24f), x(0.34f), y(0.50f), strokePaint)
                canvas.drawLine(x(0.34f), y(0.50f), x(0.66f), y(0.76f), strokePaint)
            }

            TvIconKind.MOVE_RIGHT -> {
                canvas.drawLine(x(0.34f), y(0.24f), x(0.66f), y(0.50f), strokePaint)
                canvas.drawLine(x(0.66f), y(0.50f), x(0.34f), y(0.76f), strokePaint)
            }

            TvIconKind.INPUTS -> {
                canvas.drawRoundRect(RectF(x(0.14f), y(0.30f), x(0.86f), y(0.76f)), s * 0.08f, s * 0.08f, strokePaint)
                canvas.drawLine(x(0.30f), y(0.53f), x(0.70f), y(0.53f), strokePaint)
                canvas.drawLine(x(0.36f), y(0.30f), x(0.36f), y(0.16f), strokePaint)
                canvas.drawLine(x(0.64f), y(0.30f), x(0.64f), y(0.16f), strokePaint)
            }

            TvIconKind.MIC -> {
                canvas.drawRoundRect(RectF(x(0.36f), y(0.16f), x(0.64f), y(0.56f)), s * 0.14f, s * 0.14f, strokePaint)
                canvas.drawArc(RectF(x(0.24f), y(0.34f), x(0.76f), y(0.72f)), 0f, 180f, false, strokePaint)
                canvas.drawLine(x(0.50f), y(0.72f), x(0.50f), y(0.86f), strokePaint)
                canvas.drawLine(x(0.34f), y(0.86f), x(0.66f), y(0.86f), strokePaint)
            }

            TvIconKind.PROFILE -> {
                canvas.drawCircle(x(0.50f), y(0.33f), s * 0.16f, strokePaint)
                canvas.drawArc(RectF(x(0.18f), y(0.56f), x(0.82f), y(1.00f)), 195f, 150f, false, strokePaint)
            }

            TvIconKind.SHADER -> {
                path.reset()
                path.moveTo(x(0.50f), y(0.12f))
                path.lineTo(x(0.60f), y(0.40f))
                path.lineTo(x(0.88f), y(0.50f))
                path.lineTo(x(0.60f), y(0.60f))
                path.lineTo(x(0.50f), y(0.88f))
                path.lineTo(x(0.40f), y(0.60f))
                path.lineTo(x(0.12f), y(0.50f))
                path.lineTo(x(0.40f), y(0.40f))
                path.close()
                canvas.drawPath(path, strokePaint)
            }

            TvIconKind.MUSIC -> {
                canvas.drawCircle(x(0.30f), y(0.74f), s * 0.10f, fillPaint)
                canvas.drawCircle(x(0.72f), y(0.64f), s * 0.10f, fillPaint)
                canvas.drawLine(x(0.40f), y(0.72f), x(0.40f), y(0.24f), strokePaint)
                canvas.drawLine(x(0.82f), y(0.62f), x(0.82f), y(0.16f), strokePaint)
                canvas.drawLine(x(0.40f), y(0.24f), x(0.82f), y(0.16f), strokePaint)
            }

            TvIconKind.SUN_MOON -> {
                canvas.drawCircle(x(0.50f), y(0.50f), s * 0.21f, strokePaint)
                canvas.drawLine(x(0.50f), y(0.13f), x(0.50f), y(0.21f), strokePaint)
                canvas.drawLine(x(0.50f), y(0.79f), x(0.50f), y(0.87f), strokePaint)
                canvas.drawLine(x(0.13f), y(0.50f), x(0.21f), y(0.50f), strokePaint)
                canvas.drawLine(x(0.79f), y(0.50f), x(0.87f), y(0.50f), strokePaint)
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        strokePaint.alpha = alpha
        fillPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        strokePaint.colorFilter = colorFilter
        fillPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
