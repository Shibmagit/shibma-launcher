package com.shibma.launcher.core.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.View
import androidx.annotation.RequiresApi

/**
 * Dual-tier Liquid Glass backdrop & optics engine (API 24–36):
 * - Captures underlying host view(s) into a crisp 1/4-scale downsampled texture
 *   (balanced clarity vs low memory on 1 GB RAM 720p TV boxes)
 * - Applies hardware Gaussian blur (RenderScript ScriptIntrinsicBlur on API 24–30)
 *   with calibrated 1.08x natural vibrancy boost
 * - Draws rounded frosted textures via BitmapShader so floating capsules never need clipToOutline
 * - Exposes circular-bevel AGSL refraction & spectral dispersion RuntimeShader on Android 13+ (API 33+)
 */
object RealGlassBackdropEngine {

    @Volatile
    private var isCapturing = false
    private var rsInstance: Any? = null

    private val vibrancyPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        val cm = ColorMatrix().apply { setSaturation(1.08f) }
        colorFilter = ColorMatrixColorFilter(cm)
    }

    private val shaderMatrix = Matrix()
    private val shaderPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bitmapSrcRect = Rect()
    private val bitmapSrcRectF = RectF()
    private val bitmapDstRect = Rect()
    private val drawTexturePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    @Suppress("DEPRECATION")
    fun blurBitmapInPlace(context: Context, src: Bitmap, radius: Float): Bitmap {
        val r = radius.coerceIn(1f, 25f)
        return runCatching {
            val rs = (rsInstance as? android.renderscript.RenderScript)
                ?: android.renderscript.RenderScript.create(context.applicationContext).also { rsInstance = it }
            val input = android.renderscript.Allocation.createFromBitmap(
                rs,
                src,
                android.renderscript.Allocation.MipmapControl.MIPMAP_NONE,
                android.renderscript.Allocation.USAGE_SCRIPT
            )
            val output = android.renderscript.Allocation.createTyped(rs, input.type)
            val script = android.renderscript.ScriptIntrinsicBlur.create(rs, android.renderscript.Element.U8_4(rs))
            script.setRadius(r)
            script.setInput(input)
            script.forEach(output)
            output.copyTo(src)
            input.destroy()
            output.destroy()
            script.destroy()
            src
        }.getOrDefault(src)
    }

    /**
     * Captures [source] behind [target] into an optional reusable [reuseBitmap] at 1/4 resolution
     * with balanced vibrancy and real Gaussian backdrop blur.
     */
    fun captureFrostedRegion(
        context: Context,
        source: View,
        target: View,
        radius: Float = 12f,
        reuseBitmap: Bitmap? = null,
        blurScale: Float = 0.25f
    ): Bitmap? = captureFrostedLayers(
        context = context,
        sources = listOf(source),
        target = target,
        radius = radius,
        reuseBitmap = reuseBitmap,
        blurScale = blurScale
    )

    /**
     * Captures an ordered stack of underlying [sources] (e.g., wallpaper + scrollable content)
     * directly beneath [target] without hiding unrelated overlay views or risking recursion.
     */
    fun captureFrostedLayers(
        context: Context,
        sources: List<View>,
        target: View,
        radius: Float = 12f,
        reuseBitmap: Bitmap? = null,
        blurScale: Float = 0.25f
    ): Bitmap? {
        if (isCapturing || sources.isEmpty() || target.width <= 0 || target.height <= 0) return null
        val validSources = sources.filter { it.width > 0 && it.height > 0 && it.visibility == View.VISIBLE }
        if (validSources.isEmpty()) return null
        isCapturing = true
        var scratch: Bitmap? = null
        return try {
            val scale = blurScale.coerceIn(0.125f, 0.35f)
            val bw = (target.width * scale).toInt().coerceIn(32, 360)
            val bh = (target.height * scale).toInt().coerceIn(18, 180)

            scratch = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val rawCanvas = Canvas(scratch)
            rawCanvas.drawColor(Color.BLACK)

            val dstLoc = IntArray(2)
            val srcLoc = IntArray(2)
            target.getLocationInWindow(dstLoc)
            val sx = bw.toFloat() / target.width.toFloat()
            val sy = bh.toFloat() / target.height.toFloat()

            for (source in validSources) {
                source.getLocationInWindow(srcLoc)
                val dx = (dstLoc[0] - srcLoc[0]).toFloat()
                val dy = (dstLoc[1] - srcLoc[1]).toFloat()
                rawCanvas.save()
                rawCanvas.scale(sx, sy)
                rawCanvas.translate(-dx, -dy)
                val oldVis = target.visibility
                var hidSelf = false
                if (isDescendant(target, source)) {
                    target.visibility = View.INVISIBLE
                    hidSelf = true
                }
                try {
                    source.draw(rawCanvas)
                } finally {
                    if (hidSelf) target.visibility = oldVis
                }
                rawCanvas.restore()
            }

            val out = if (reuseBitmap != null && !reuseBitmap.isRecycled && reuseBitmap.width == bw && reuseBitmap.height == bh) {
                reuseBitmap
            } else {
                Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            }
            val outCanvas = Canvas(out)
            outCanvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
            outCanvas.drawBitmap(scratch, 0f, 0f, vibrancyPaint)
            blurBitmapInPlace(context, out, radius.coerceIn(4f, 22f))
            out
        } catch (_: Throwable) {
            null
        } finally {
            scratch?.recycle()
            isCapturing = false
        }
    }

    /**
     * Captures a full-screen 1/6-scale frosted screenshot of [source] once (e.g., Control Center backdrop).
     */
    fun captureFullScreenFrosted(context: Context, source: View, radius: Float = 20f): Bitmap? {
        if (isCapturing || source.width <= 0 || source.height <= 0) return null
        isCapturing = true
        return try {
            val bw = (source.width / 6).coerceIn(72, 280)
            val bh = (source.height / 6).coerceIn(40, 160)
            val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.scale(bw.toFloat() / source.width.toFloat(), bh.toFloat() / source.height.toFloat())
            source.draw(canvas)

            val boosted = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            Canvas(boosted).drawBitmap(bmp, 0f, 0f, vibrancyPaint)
            bmp.recycle()
            blurBitmapInPlace(context, boosted, radius)
        } catch (_: Throwable) {
            null
        } finally {
            isCapturing = false
        }
    }

    fun drawBlurredTexture(canvas: Canvas, blurred: Bitmap, width: Int, height: Int, alpha: Int = 235) {
        if (blurred.isRecycled || width <= 0 || height <= 0) return
        drawTexturePaint.alpha = alpha.coerceIn(0, 255)
        bitmapSrcRect.set(0, 0, blurred.width, blurred.height)
        bitmapDstRect.set(0, 0, width, height)
        canvas.drawBitmap(blurred, bitmapSrcRect, bitmapDstRect, drawTexturePaint)
    }

    /**
     * Renders [blurred] strictly inside a rounded capsule/rect using a BitmapShader so the caller
     * does NOT need `clipToOutline = true` (allowing lifted lens pills to overflow cleanly).
     */
    fun drawRoundedBitmap(
        canvas: Canvas,
        blurred: Bitmap,
        rect: RectF,
        cornerRadius: Float,
        alpha: Int = 235
    ) {
        if (blurred.isRecycled || rect.isEmpty) return
        val shader = BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        bitmapSrcRectF.set(0f, 0f, blurred.width.toFloat(), blurred.height.toFloat())
        shaderMatrix.reset()
        shaderMatrix.setRectToRect(bitmapSrcRectF, rect, Matrix.ScaleToFit.FILL)
        shader.setLocalMatrix(shaderMatrix)
        shaderPaint.shader = shader
        shaderPaint.alpha = alpha.coerceIn(0, 255)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, shaderPaint)
        shaderPaint.shader = null
    }

    private fun isDescendant(child: View, ancestor: View): Boolean {
        var cur = child.parent
        while (cur is View) {
            if (cur === ancestor) return true
            cur = cur.parent
        }
        return false
    }
}

/**
 * Android 13+ (API 33+) AGSL RuntimeShader optical lens engine:
 * - Circular arc SDF bevel profile (`1 - sqrt(1 - x^2)`) keeping centers optically crisp
 * - Corner-weighted 6-band spectral dispersion (red, orange, yellow, green, blue, violet)
 * - Soft 45-degree directional edge catchlight concentrated strictly on the hairline rim
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object AgslLiquidLensShader {

    private const val LENS_SHADER = """
        uniform shader content;
        uniform float2 size;
        uniform float corner;
        uniform float bevel;
        uniform float refractPx;
        uniform float dispersion;
        uniform float2 lightDir;
        uniform float specStrength;

        float sdRoundRect(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + r;
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        float circleMap(float x) {
            float c = clamp(x, 0.0, 1.0);
            return 1.0 - sqrt(max(1.0 - c * c, 0.0));
        }

        half4 main(float2 coord) {
            float2 halfSize = size * 0.5;
            float2 p = coord - halfSize;
            float r = min(corner, min(halfSize.x, halfSize.y));
            float d = sdRoundRect(p, halfSize, r);
            float cov = clamp(0.5 - d / 1.5, 0.0, 1.0);
            if (cov <= 0.004) return half4(0.0);

            float2 n = float2(
                sdRoundRect(p + float2(1.0, 0.0), halfSize, r) - sdRoundRect(p - float2(1.0, 0.0), halfSize, r),
                sdRoundRect(p + float2(0.0, 1.0), halfSize, r) - sdRoundRect(p - float2(0.0, 1.0), halfSize, r)
            );
            float nl = length(n);
            n = (nl > 0.0001) ? (n / nl) : float2(0.0, -1.0);

            float bevelW = max(bevel, 1.0);
            float edgeT = clamp(1.0 + d / bevelW, 0.0, 1.0);
            float profile = circleMap(edgeT);
            float2 baseOffset = n * (-profile * refractPx);

            float cornerWeight = clamp(abs(p.x * p.y) / max(halfSize.x * halfSize.y, 1.0) * 3.4, 0.08, 1.0);
            float dispAmt = dispersion * profile * cornerWeight;

            float2 minC = float2(1.0);
            float2 maxC = size - float2(1.0);
            float3 col;
            if (dispAmt > 0.002) {
                float2 dStep = baseOffset * dispAmt;
                float rS = content.eval(clamp(coord + baseOffset - dStep * 2.0, minC, maxC)).r;
                float oR = content.eval(clamp(coord + baseOffset - dStep, minC, maxC)).r;
                float gS = content.eval(clamp(coord + baseOffset, minC, maxC)).g;
                float yG = content.eval(clamp(coord + baseOffset - dStep * 0.5, minC, maxC)).g;
                float cB = content.eval(clamp(coord + baseOffset + dStep * 0.75, minC, maxC)).b;
                float vB = content.eval(clamp(coord + baseOffset + dStep * 2.0, minC, maxC)).b;
                col = float3(
                    rS * 0.65 + oR * 0.35,
                    gS * 0.65 + yG * 0.35,
                    cB * 0.55 + vB * 0.45
                );
            } else {
                half4 s = content.eval(clamp(coord + baseOffset, minC, maxC));
                col = float3(s.r, s.g, s.b);
            }

            float dirCatch = pow(abs(dot(n, normalize(lightDir))), 3.2);
            float rimMask = clamp(1.0 - abs(d + 0.8) / 1.8, 0.0, 1.0);
            col += float3(rimMask * (0.14 + 0.56 * dirCatch) * specStrength);
            return half4(clamp(col, 0.0, 1.0) * cov, cov);
        }
    """

    @Volatile
    private var shaderBroken = false

    fun createLensRenderEffect(
        w: Float,
        h: Float,
        cornerPx: Float,
        bevelPx: Float,
        refractPx: Float,
        dispersion: Float,
        specStrength: Float
    ): RenderEffect? {
        if (shaderBroken || w <= 4f || h <= 4f) return null
        return runCatching {
            val shader = RuntimeShader(LENS_SHADER)
            shader.setFloatUniform("size", w, h)
            shader.setFloatUniform("corner", cornerPx)
            shader.setFloatUniform("bevel", bevelPx)
            shader.setFloatUniform("refractPx", refractPx)
            shader.setFloatUniform("dispersion", dispersion)
            shader.setFloatUniform("lightDir", -0.707f, -0.707f)
            shader.setFloatUniform("specStrength", specStrength)
            RenderEffect.createRuntimeShaderEffect(shader, "content")
        }.onFailure {
            shaderBroken = true
        }.getOrNull()
    }
}
