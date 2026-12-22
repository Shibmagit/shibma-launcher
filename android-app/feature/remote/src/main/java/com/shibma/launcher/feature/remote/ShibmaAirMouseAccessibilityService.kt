package com.shibma.launcher.feature.remote

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.system.ShibmaPrefs
import kotlin.math.hypot

/**
 * System-wide AccessibilityService + transparent WindowManager Air Mouse overlay.
 * Allows CARO TV Remote UDP Air Mouse packets (move, click, hold-and-drag, vertical/sideways scroll,
 * Back/Home gestures) to work seamlessly inside YouTube, NetMirror, Play Store & all third-party TV apps
 * with zero idle overhead when turned off.
 */
class ShibmaAirMouseAccessibilityService : AccessibilityService() {

    fun interface ForegroundPacketHandler {
        fun onGlobalAirMousePacket(packet: CaroInputPacket, pointerX: Float, pointerY: Float): Boolean
    }

    private var windowManager: WindowManager? = null
    private var globalOverlayView: AirMouseOverlayView? = null
    private var bridgeServer: CaroBridgeServer? = null
    private var activeBridgePort: Int = -1
    private var prefs: ShibmaPrefs? = null

    private var dragOriginX = -1f
    private var dragOriginY = -1f

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        prefs = ShibmaPrefs(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        syncConfig()
    }

    override fun onDestroy() {
        teardownGlobalBridgeAndOverlay()
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    fun isOwningCaroBridge(): Boolean = bridgeServer?.isAlive() == true

    fun restartBridgeNow(): Boolean {
        val p = prefs ?: return false
        val port = p.getCaroBridgePort()
        bridgeServer?.close()
        bridgeServer = null
        activeBridgePort = -1
        if (!p.isCaroBridgeEnabled() || !p.isAirMouseEnabled()) return false
        syncConfig()
        return bridgeServer?.isAlive() == true
    }

    fun syncConfig() {
        val p = prefs ?: return
        val enabled = p.isCaroBridgeEnabled() && p.isAirMouseEnabled()
        if (!enabled) {
            teardownGlobalBridgeAndOverlay()
            return
        }

        ensureGlobalOverlayAttached()
        val cfg = p.getThemeConfig()
        val style = runCatching { PointerTheme.valueOf(p.getPointerStyle()) }.getOrDefault(PointerTheme.PRISM)
        val accent = ThemeEngine.resolve(cfg).accentColor
        globalOverlayView?.updateConfig(
            PointerConfig(
                enabled = true,
                theme = style,
                sizeDp = p.getPointerSizeDp(),
                speedScale = p.getPointerSpeed(),
                autoHideDelayMs = p.getPointerAutoHideSec() * 1000L,
                customColor = accent
            )
        )

        val port = p.getCaroBridgePort()
        val existing = bridgeServer
        if (existing == null || !existing.isAlive() || activeBridgePort != port) {
            existing?.close()
            activeBridgePort = port
            bridgeServer = CaroBridgeServer(port) { pkt ->
                handleGlobalPacket(pkt)
            }.also { it.start() }
        }
    }

    private fun ensureGlobalOverlayAttached() {
        if (globalOverlayView != null) return
        val wm = windowManager ?: return
        val view = AirMouseOverlayView(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        runCatching {
            wm.addView(view, lp)
            globalOverlayView = view
        }
    }

    private fun teardownGlobalBridgeAndOverlay() {
        bridgeServer?.close()
        bridgeServer = null
        activeBridgePort = -1
        globalOverlayView?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
        globalOverlayView = null
        dragOriginX = -1f
        dragOriginY = -1f
    }

    private fun handleGlobalPacket(packet: CaroInputPacket) {
        val overlay = globalOverlayView ?: return
        if (packet.dx != 0f || packet.dy != 0f || overlay.currentPosition() == null) {
            overlay.applyInputPacket(packet)
        }
        val pos = overlay.currentPosition() ?: return
        val px = pos.first
        val py = pos.second

        if (packet.dragActive == true) {
            overlay.setDragging(true)
        } else if (packet.dragActive == false) {
            overlay.setDragging(false)
        }

        // When Shibma Launcher Home/Studio is active, let it process hover highlights & live drag directly
        val fg = foregroundHandler
        if (fg != null && fg.onGlobalAirMousePacket(packet, px, py)) {
            if (packet.dragActive == true) {
                dragOriginX = -1f
                dragOriginY = -1f
            }
            return
        }

        // Third-party app mode (YouTube, NetMirror, Play Store, Settings, etc.)
        when (packet.gesture?.lowercase()) {
            "back" -> {
                performGlobalAction(GLOBAL_ACTION_BACK)
                return
            }
            "home" -> {
                performGlobalAction(GLOBAL_ACTION_HOME)
                return
            }
            "recents" -> {
                performGlobalAction(GLOBAL_ACTION_RECENTS)
                return
            }
        }

        if (packet.dragActive == true && dragOriginX < 0f) {
            dragOriginX = px
            dragOriginY = py
        } else if (packet.dragActive == false && dragOriginX >= 0f) {
            val sx = dragOriginX
            val sy = dragOriginY
            dragOriginX = -1f
            dragOriginY = -1f
            if (hypot(px - sx, py - sy) > 10f) {
                performDrag(sx, sy, px, py)
            } else {
                performTap(px, py)
            }
            return
        }

        if (packet.primaryClick) {
            performTap(px, py)
        }
        if (packet.secondaryClick) {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
        if (packet.scrollVertical != 0f) {
            val step = (packet.scrollVertical.coerceIn(-4f, 4f)) * 180f
            performScroll(px, py, 0f, step)
        }
        if (packet.scrollHorizontal != 0f) {
            val step = -(packet.scrollHorizontal.coerceIn(-4f, 4f)) * 180f
            performScroll(px, py, step, 0f)
        }
    }

    fun performTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f)) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 45L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun performDrag(startX: Float, startY: Float, endX: Float, endY: Float): Boolean {
        val path = Path().apply {
            moveTo(startX.coerceAtLeast(1f), startY.coerceAtLeast(1f))
            lineTo(endX.coerceAtLeast(1f), endY.coerceAtLeast(1f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 260L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun performScroll(x: Float, y: Float, dx: Float, dy: Float): Boolean {
        val sx = x.coerceAtLeast(1f)
        val sy = y.coerceAtLeast(1f)
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo((sx + dx).coerceAtLeast(1f), (sy + dy).coerceAtLeast(1f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 150L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    companion object {
        @Volatile
        var instance: ShibmaAirMouseAccessibilityService? = null
            private set

        @Volatile
        var foregroundHandler: ForegroundPacketHandler? = null
    }
}
