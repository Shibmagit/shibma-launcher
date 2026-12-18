package com.shibma.launcher.core.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates crisp, memory-light 960x540 dithered nature scenery wallpapers on demand
 * (~2 MB total for active scene; 0 MB when switched to solid/orbs) for both the Home
 * backdrop and Aerial Screensaver without bloating APK size with multi-megabyte photos.
 */
object NatureWallpaperRenderer {

    private var cachedKey: String? = null
    private var cachedBitmap: Bitmap? = null

    fun getOrRender(
        style: WallpaperStyle,
        @ColorInt accentHint: Int,
        lowRam: Boolean
    ): Bitmap? {
        if (!style.isNatureScene) return null
        val w = if (lowRam) 854 else 960
        val h = if (lowRam) 480 else 540
        val key = "${style.name}_${w}x${h}_${accentHint}"
        val existing = cachedBitmap
        if (cachedKey == key && existing != null && !existing.isRecycled) {
            return existing
        }

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        when (style) {
            WallpaperStyle.ALPINE_TWILIGHT -> renderAlpineTwilight(c, w.toFloat(), h.toFloat(), accentHint)
            WallpaperStyle.AURORA_FOREST -> renderAuroraForest(c, w.toFloat(), h.toFloat())
            WallpaperStyle.OCEAN_HORIZON -> renderOceanHorizon(c, w.toFloat(), h.toFloat())
            WallpaperStyle.DESERT_NIGHT -> renderDesertNight(c, w.toFloat(), h.toFloat())
            else -> Unit
        }
        existing?.recycle()
        cachedKey = key
        cachedBitmap = bmp
        return bmp
    }

    fun release() {
        cachedBitmap?.recycle()
        cachedBitmap = null
        cachedKey = null
    }

    private fun renderAlpineTwilight(c: Canvas, w: Float, h: Float, @ColorInt accentHint: Int) {
        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        val warmHorizon = ColorUtils.blendARGB(0xFF8B3A62.toInt(), accentHint, 0.22f)
        skyPaint.shader = LinearGradient(
            0f, 0f, 0f, h * 0.66f,
            intArrayOf(0xFF040814.toInt(), 0xFF0F1D3A.toInt(), 0xFF2B3560.toInt(), warmHorizon),
            floatArrayOf(0f, 0.42f, 0.76f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, skyPaint)

        drawStars(c, w, h * 0.48f, count = 70, maxAlpha = 175)

        // Subtle glowing twilight dome behind peaks
        drawGlowOrb(c, w * 0.62f, h * 0.56f, w * 0.46f, Color.argb(125, 255, 165, 130))

        // Far misty mountain ridge
        drawRidge(c, w, h, 0.54f, 0.14f, seed = 1.1f, colorTop = 0xFF202A4D.toInt(), colorBot = 0xFF151E3B.toInt())
        // Mid ridge
        drawRidge(c, w, h, 0.63f, 0.12f, seed = 2.7f, colorTop = 0xFF16203B.toInt(), colorBot = 0xFF0D1429.toInt())
        // Foreground dark alpine silhouette
        drawRidge(c, w, h, 0.72f, 0.10f, seed = 4.2f, colorTop = 0xFF0D1324.toInt(), colorBot = 0xFF060914.toInt())

        // Calm valley lake reflection band at bottom 22%
        val lakePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        lakePaint.shader = LinearGradient(
            0f, h * 0.76f, 0f, h,
            intArrayOf(0xAA0C1732.toInt(), 0xFF070C1A.toInt(), 0xFF04060D.toInt()),
            null, Shader.TileMode.CLAMP
        )
        c.drawRect(0f, h * 0.76f, w, h, lakePaint)
        drawGlowOrb(c, w * 0.62f, h * 0.80f, w * 0.30f, Color.argb(54, 240, 145, 120))
    }

    private fun renderAuroraForest(c: Canvas, w: Float, h: Float) {
        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        skyPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(0xFF02060E.toInt(), 0xFF061626.toInt(), 0xFF071B2A.toInt(), 0xFF040912.toInt()),
            floatArrayOf(0f, 0.38f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, skyPaint)
        drawStars(c, w, h * 0.60f, count = 95, maxAlpha = 200)

        // Northern lights vertical/curtain ribbons
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (band in 0..2) {
            val baseY = h * (0.28f + band * 0.08f)
            val path = Path().apply {
                moveTo(0f, baseY)
                var x = 0f
                while (x <= w + 32f) {
                    val nx = x / w
                    val y = baseY + sin(nx * 5.2f + band * 1.4f) * h * 0.07f
                    lineTo(x, y)
                    x += 24f
                }
                lineTo(w, baseY + h * 0.24f)
                lineTo(0f, baseY + h * 0.24f)
                close()
            }
            val c1 = when (band) {
                0 -> Color.argb(95, 16, 235, 175)
                1 -> Color.argb(72, 56, 189, 248)
                else -> Color.argb(65, 168, 85, 247)
            }
            p.shader = LinearGradient(0f, baseY - h * 0.08f, 0f, baseY + h * 0.24f, c1, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawPath(path, p)
        }

        // Mist layer + layered pine silhouettes
        drawGlowOrb(c, w * 0.5f, h * 0.72f, w * 0.65f, Color.argb(46, 56, 210, 190))
        drawRidge(c, w, h, 0.68f, 0.07f, seed = 1.9f, colorTop = 0xFF0A1926.toInt(), colorBot = 0xFF050D16.toInt())
        drawPineTreeline(c, w, h, baseY = h * 0.80f, color = 0xFF030810.toInt())
    }

    private fun renderOceanHorizon(c: Canvas, w: Float, h: Float) {
        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        skyPaint.shader = LinearGradient(
            0f, 0f, 0f, h * 0.58f,
            intArrayOf(0xFF040B1A.toInt(), 0xFF0B2545.toInt(), 0xFF1B4965.toInt(), 0xFF5FA8D3.toInt()),
            floatArrayOf(0f, 0.40f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, skyPaint)
        drawStars(c, w, h * 0.35f, count = 48, maxAlpha = 140)
        drawGlowOrb(c, w * 0.50f, h * 0.55f, w * 0.42f, Color.argb(120, 210, 240, 255))

        // Distant coastal headlands
        drawRidge(c, w, h, 0.56f, 0.045f, seed = 3.2f, colorTop = 0xFF102A43.toInt(), colorBot = 0xFF0B1F33.toInt())

        // Deep ocean foreground
        val seaPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        seaPaint.shader = LinearGradient(
            0f, h * 0.58f, 0f, h,
            intArrayOf(0xFF103452.toInt(), 0xFF091E36.toInt(), 0xFF040B18.toInt()),
            null, Shader.TileMode.CLAMP
        )
        c.drawRect(0f, h * 0.58f, w, h, seaPaint)

        // Moonlit shimmer ripples on water
        val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 26) {
            val ry = h * (0.60f + i * 0.015f)
            val span = w * (0.18f + (i / 26f) * 0.16f) * (0.5f + 0.5f * cos(i * 1.7f))
            val alpha = (68 - i * 2).coerceIn(10, 70)
            ripplePaint.color = Color.argb(alpha, 210, 238, 255)
            c.drawRoundRect(w * 0.5f - span, ry, w * 0.5f + span, ry + 1.8f, 1f, 1f, ripplePaint)
        }
    }

    private fun renderDesertNight(c: Canvas, w: Float, h: Float) {
        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        skyPaint.shader = LinearGradient(
            0f, 0f, 0f, h * 0.68f,
            intArrayOf(0xFF060512.toInt(), 0xFF191233.toInt(), 0xFF3E2247.toInt(), 0xFF8C4346.toInt()),
            floatArrayOf(0f, 0.42f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w, h, skyPaint)
        drawStars(c, w, h * 0.52f, count = 85, maxAlpha = 195)
        drawGlowOrb(c, w * 0.34f, h * 0.62f, w * 0.44f, Color.argb(95, 245, 130, 100))

        drawRidge(c, w, h, 0.62f, 0.08f, seed = 5.4f, colorTop = 0xFF2B192E.toInt(), colorBot = 0xFF1A0E1E.toInt())
        drawRidge(c, w, h, 0.74f, 0.06f, seed = 0.8f, colorTop = 0xFF160B18.toInt(), colorBot = 0xFF09050B.toInt())
    }

    private fun drawRidge(
        c: Canvas,
        w: Float,
        h: Float,
        baseFracY: Float,
        ampFracY: Float,
        seed: Float,
        @ColorInt colorTop: Int,
        @ColorInt colorBot: Int
    ) {
        val path = Path().apply {
            moveTo(0f, h)
            val steps = 40
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val x = t * w
                val n1 = sin(t * 4.5f + seed) * 0.55f
                val n2 = cos(t * 9.8f + seed * 1.7f) * 0.30f
                val n3 = sin(t * 19.0f + seed * 2.3f) * 0.15f
                val y = h * baseFracY - h * ampFracY * (0.5f + n1 + n2 + n3)
                lineTo(x, y)
            }
            lineTo(w, h)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            shader = LinearGradient(0f, h * (baseFracY - ampFracY), 0f, h, colorTop, colorBot, Shader.TileMode.CLAMP)
        }
        c.drawPath(path, paint)
    }

    private fun drawPineTreeline(c: Canvas, w: Float, h: Float, baseY: Float, @ColorInt color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        c.drawRect(0f, baseY, w, h, paint)
        val path = Path()
        var x = 0f
        var idx = 0
        while (x < w + 18f) {
            val treeH = h * (0.045f + ((idx * 37) % 10) / 160f)
            val halfW = treeH * 0.38f
            path.moveTo(x, baseY - treeH)
            path.lineTo(x - halfW, baseY + 4f)
            path.lineTo(x + halfW, baseY + 4f)
            path.close()
            x += halfW * 1.35f
            idx++
        }
        c.drawPath(path, paint)
    }

    private fun drawStars(c: Canvas, w: Float, maxY: Float, count: Int, maxAlpha: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until count) {
            val sx = ((i * 193 + 37) % 1000) / 1000f * w
            val sy = ((i * 317 + 53) % 1000) / 1000f * maxY
            val a = (maxAlpha * (0.35f + 0.65f * ((i % 5) / 4f))).toInt()
            val r = if (i % 9 == 0) 1.7f else if (i % 3 == 0) 1.2f else 0.85f
            p.color = Color.argb(a, 240, 246, 255)
            c.drawCircle(sx, sy, r, p)
        }
    }

    private fun drawGlowOrb(c: Canvas, cx: Float, cy: Float, radius: Float, @ColorInt centerColor: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, radius, centerColor, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        c.drawCircle(cx, cy, radius, p)
    }
}
