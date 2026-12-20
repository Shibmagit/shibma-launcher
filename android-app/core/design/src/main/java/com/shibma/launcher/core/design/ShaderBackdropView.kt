package com.shibma.launcher.core.design

import android.content.Context
import android.graphics.Color
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Adaptive-resolution OpenGL ES 2.0 procedural shader backdrop view:
 * - Scales internal EGL surface (0.32x–0.78x) via holder.setFixedSize so Android's GPU scaler
 *   upscales softly with tiny memory & fill-rate cost (great on 1 GB Mali-450 boxes & 4K TVs alike)
 * - Strictly honors FPS caps (15 / 20 / 30 / 60 fps) via RENDERMODE_WHEN_DIRTY
 * - Smoothly glides interactive focus lighting (uFocusPos / uFocusColor) when D-pad or Air Mouse moves
 * - Auto-pauses completely when hidden/paused and invokes [onShaderUnavailable] if EGL/compile fails
 */
class ShaderBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    var onShaderUnavailable: (() -> Unit)? = null

    private val rendererImpl = QuadShaderRenderer {
        post {
            visibility = View.GONE
            onShaderUnavailable?.invoke()
        }
    }

    private var activeTheme: ShaderTheme = ShaderTheme.OFF
    private var activeFpsCap: Int = 30
    private var activeScale: Float = 0.45f
    private var externallyPaused = false
    private var tickRunning = false
    private val frameHandler = Handler(Looper.getMainLooper())
    private val frameTick = object : Runnable {
        override fun run() {
            if (!tickRunning || externallyPaused || visibility != View.VISIBLE || activeTheme == ShaderTheme.OFF) {
                tickRunning = false
                return
            }
            requestRender()
            val delayMs = (1000L / activeFpsCap.coerceIn(12, 60)).coerceAtLeast(16L)
            frameHandler.postDelayed(this, delayMs)
        }
    }

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(rendererImpl)
        renderMode = RENDERMODE_WHEN_DIRTY
        visibility = View.GONE
    }

    fun applyConfig(
        config: ShaderConfig,
        tierDefaultScale: Float,
        tierDefaultFps: Int,
        primaryAccent: Int,
        secondaryAccent: Int,
        isDark: Boolean,
        dimAlpha: Float,
        reduceMotion: Boolean
    ) {
        val enabled = config.theme != ShaderTheme.OFF && !reduceMotion
        if (!enabled) {
            activeTheme = ShaderTheme.OFF
            stopTick()
            visibility = View.GONE
            return
        }

        val scale = config.resolveRenderScale(tierDefaultScale)
        val fps = config.resolveFpsCap(tierDefaultFps)
        val needsSizeUpdate = kotlin.math.abs(scale - activeScale) > 0.03f
        activeTheme = config.theme
        activeScale = scale
        activeFpsCap = fps

        val pCol = when (config.colorHarmony) {
            ShaderColorHarmony.THEME_PRESET -> config.theme.primaryHex
            ShaderColorHarmony.FOLLOW_FOCUS, ShaderColorHarmony.CUSTOM_ACCENT -> primaryAccent
        }
        val sCol = when (config.colorHarmony) {
            ShaderColorHarmony.THEME_PRESET -> config.theme.secondaryHex
            ShaderColorHarmony.FOLLOW_FOCUS, ShaderColorHarmony.CUSTOM_ACCENT -> secondaryAccent
        }

        queueEvent {
            rendererImpl.configure(
                theme = config.theme,
                primary = pCol,
                secondary = sCol,
                speed = config.speed,
                intensity = config.intensity,
                dim = dimAlpha.coerceIn(0f, 0.85f),
                isDark = isDark,
                interactiveFocus = config.interactiveFocusLight
            )
        }
        if (visibility != View.VISIBLE) visibility = View.VISIBLE
        if (needsSizeUpdate && width > 0 && height > 0) {
            updateSurfaceFixedSize(width, height)
        }
        requestRender()
        startTickIfNeeded()
    }

    fun setFocusLight(normX: Float, normY: Float, @androidx.annotation.ColorInt color: Int) {
        if (activeTheme == ShaderTheme.OFF) return
        val nx = normX.coerceIn(0f, 1f)
        val ny = (1f - normY).coerceIn(0f, 1f) // OpenGL Y origin is bottom-left
        queueEvent {
            rendererImpl.setFocusTarget(nx, ny, color)
        }
    }

    fun setExternallyPaused(paused: Boolean) {
        if (externallyPaused == paused) return
        externallyPaused = paused
        if (paused) stopTick() else startTickIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        startTickIfNeeded()
    }

    override fun onPause() {
        stopTick()
        super.onPause()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) updateSurfaceFixedSize(w, h)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == View.VISIBLE) startTickIfNeeded() else stopTick()
    }

    override fun onDetachedFromWindow() {
        stopTick()
        super.onDetachedFromWindow()
    }

    private fun updateSurfaceFixedSize(viewW: Int, viewH: Int) {
        val sw = (viewW * activeScale).toInt().coerceIn(240, 1280)
        val sh = (viewH * activeScale).toInt().coerceIn(135, 720)
        holder.setFixedSize(sw, sh)
    }

    private fun startTickIfNeeded() {
        if (tickRunning || externallyPaused || visibility != View.VISIBLE || activeTheme == ShaderTheme.OFF) return
        tickRunning = true
        frameHandler.removeCallbacks(frameTick)
        frameHandler.post(frameTick)
    }

    private fun stopTick() {
        tickRunning = false
        frameHandler.removeCallbacks(frameTick)
    }

    private class QuadShaderRenderer(
        private val onFailure: () -> Unit
    ) : Renderer {

        private val quadVertices: FloatBuffer = ByteBuffer
            .allocateDirect(8 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
                position(0)
            }

        private var width = 1
        private var height = 1
        private var programId = 0
        private var compiledTheme: ShaderTheme? = null
        private var desiredTheme: ShaderTheme = ShaderTheme.OFF

        private var aPosLoc = -1
        private var uResLoc = -1
        private var uTimeLoc = -1
        private var uPrimaryLoc = -1
        private var uSecondaryLoc = -1
        private var uFocusPosLoc = -1
        private var uFocusColLoc = -1
        private var uIntensityLoc = -1
        private var uDimLoc = -1
        private var uDarkLoc = -1

        private var primaryRgb = floatArrayOf(0.22f, 0.74f, 0.97f)
        private var secondaryRgb = floatArrayOf(0.66f, 0.33f, 0.97f)
        private var speed = 1f
        private var intensity = 0.85f
        private var dim = 0.30f
        private var isDark = 1f
        private var interactiveFocus = true

        private var curFocusX = 0.5f
        private var curFocusY = 0.5f
        private var tgtFocusX = 0.5f
        private var tgtFocusY = 0.5f
        private var curFocusRgb = floatArrayOf(0.22f, 0.74f, 0.97f)
        private var tgtFocusRgb = floatArrayOf(0.22f, 0.74f, 0.97f)

        private var startMs = SystemClock.uptimeMillis()
        private var failed = false

        fun configure(
            theme: ShaderTheme,
            primary: Int,
            secondary: Int,
            speed: Float,
            intensity: Float,
            dim: Float,
            isDark: Boolean,
            interactiveFocus: Boolean
        ) {
            desiredTheme = theme
            primaryRgb = rgb(primary)
            secondaryRgb = rgb(secondary)
            this.speed = speed.coerceIn(0.1f, 2.5f)
            this.intensity = intensity.coerceIn(0.2f, 1.5f)
            this.dim = dim.coerceIn(0f, 0.85f)
            this.isDark = if (isDark) 1f else 0f
            this.interactiveFocus = interactiveFocus
        }

        fun setFocusTarget(nx: Float, ny: Float, color: Int) {
            tgtFocusX = nx
            tgtFocusY = ny
            tgtFocusRgb = rgb(color)
        }

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            compiledTheme = null
            programId = 0
            startMs = SystemClock.uptimeMillis()
            failed = false
        }

        override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
            width = w.coerceAtLeast(1)
            height = h.coerceAtLeast(1)
            GLES20.glViewport(0, 0, width, height)
        }

        override fun onDrawFrame(gl: GL10?) {
            if (failed || desiredTheme == ShaderTheme.OFF) return
            if (compiledTheme != desiredTheme || programId == 0) {
                if (!compileProgram(desiredTheme)) {
                    failed = true
                    onFailure()
                    return
                }
            }

            curFocusX += (tgtFocusX - curFocusX) * 0.14f
            curFocusY += (tgtFocusY - curFocusY) * 0.14f
            for (c in 0..2) {
                curFocusRgb[c] += (tgtFocusRgb[c] - curFocusRgb[c]) * 0.14f
            }

            val elapsedSec = ((SystemClock.uptimeMillis() - startMs) / 1000f) * speed
            GLES20.glUseProgram(programId)
            GLES20.glUniform2f(uResLoc, width.toFloat(), height.toFloat())
            GLES20.glUniform1f(uTimeLoc, elapsedSec)
            GLES20.glUniform3f(uPrimaryLoc, primaryRgb[0], primaryRgb[1], primaryRgb[2])
            GLES20.glUniform3f(uSecondaryLoc, secondaryRgb[0], secondaryRgb[1], secondaryRgb[2])
            GLES20.glUniform2f(uFocusPosLoc, curFocusX, curFocusY)
            if (interactiveFocus) {
                GLES20.glUniform3f(uFocusColLoc, curFocusRgb[0], curFocusRgb[1], curFocusRgb[2])
            } else {
                GLES20.glUniform3f(uFocusColLoc, 0f, 0f, 0f)
            }
            GLES20.glUniform1f(uIntensityLoc, intensity)
            GLES20.glUniform1f(uDimLoc, dim)
            GLES20.glUniform1f(uDarkLoc, isDark)

            GLES20.glEnableVertexAttribArray(aPosLoc)
            GLES20.glVertexAttribPointer(aPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadVertices)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(aPosLoc)
        }

        private fun compileProgram(theme: ShaderTheme): Boolean {
            if (programId != 0) {
                GLES20.glDeleteProgram(programId)
                programId = 0
            }
            val vs = loadShader(GLES20.GL_VERTEX_SHADER, ShaderLibraryGlsl.VERTEX_SHADER)
            if (vs == 0) return false
            val fs = loadShader(GLES20.GL_FRAGMENT_SHADER, ShaderLibraryGlsl.fragmentSourceFor(theme))
            if (fs == 0) {
                GLES20.glDeleteShader(vs)
                return false
            }
            val prog = GLES20.glCreateProgram()
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
            val status = IntArray(1)
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
            if (status[0] == 0) {
                GLES20.glDeleteProgram(prog)
                return false
            }
            programId = prog
            compiledTheme = theme
            aPosLoc = GLES20.glGetAttribLocation(prog, "aPosition")
            uResLoc = GLES20.glGetUniformLocation(prog, "uResolution")
            uTimeLoc = GLES20.glGetUniformLocation(prog, "uTime")
            uPrimaryLoc = GLES20.glGetUniformLocation(prog, "uPrimary")
            uSecondaryLoc = GLES20.glGetUniformLocation(prog, "uSecondary")
            uFocusPosLoc = GLES20.glGetUniformLocation(prog, "uFocusPos")
            uFocusColLoc = GLES20.glGetUniformLocation(prog, "uFocusColor")
            uIntensityLoc = GLES20.glGetUniformLocation(prog, "uIntensity")
            uDimLoc = GLES20.glGetUniformLocation(prog, "uDim")
            uDarkLoc = GLES20.glGetUniformLocation(prog, "uDark")
            return true
        }

        private fun loadShader(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            if (s == 0) return 0
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
            val status = IntArray(1)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                GLES20.glDeleteShader(s)
                return 0
            }
            return s
        }

        private fun rgb(color: Int): FloatArray = floatArrayOf(
            Color.red(color) / 255f,
            Color.green(color) / 255f,
            Color.blue(color) / 255f
        )
    }
}
