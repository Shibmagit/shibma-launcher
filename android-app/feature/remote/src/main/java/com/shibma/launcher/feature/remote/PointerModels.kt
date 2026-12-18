package com.shibma.launcher.feature.remote

import android.graphics.Color
import androidx.annotation.ColorInt

enum class PointerTheme(val displayName: String) {
    CLASSIC("Classic"),
    PRISM("Prism Glass"),
    DOT("Glowing Dot"),
    CUSTOM("Custom")
}

data class PointerConfig(
    val theme: PointerTheme = PointerTheme.PRISM,
    val sizeDp: Float = 24f,
    val speedScale: Float = 1.0f,
    val sensitivity: Float = 1.0f,
    val acceleration: Boolean = true,
    val autoHideDelayMs: Long = 5000L,
    val trailEnabled: Boolean = false,
    @ColorInt val customColor: Int = Color.CYAN
)

/**
 * Transport-agnostic input packet contract designed for standard Android mice,
 * Bluetooth HID mice, and future CARO TV Remote low-latency air mouse streams.
 */
data class CaroInputPacket(
    val dx: Float,
    val dy: Float,
    val scrollVertical: Float = 0f,
    val scrollHorizontal: Float = 0f,
    val primaryClick: Boolean = false,
    val secondaryClick: Boolean = false
)
