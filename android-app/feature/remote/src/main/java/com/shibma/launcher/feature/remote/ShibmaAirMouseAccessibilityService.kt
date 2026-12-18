package com.shibma.launcher.feature.remote

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

/**
 * Strictly opt-in AccessibilityService allowing virtual Air Mouse clicks and scrolls
 * to reach third-party TV apps without requiring root (API 24+).
 */
class ShibmaAirMouseAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    fun performTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 45L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun performScroll(x: Float, y: Float, dx: Float, dy: Float): Boolean {
        val path = Path().apply {
            moveTo(x, y)
            lineTo((x + dx).coerceAtLeast(1f), (y + dy).coerceAtLeast(1f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 140L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    companion object {
        @Volatile
        var instance: ShibmaAirMouseAccessibilityService? = null
            private set
    }
}
