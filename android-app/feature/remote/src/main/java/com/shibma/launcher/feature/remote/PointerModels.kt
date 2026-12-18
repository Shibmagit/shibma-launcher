package com.shibma.launcher.feature.remote

import androidx.annotation.ColorInt
import org.json.JSONObject

enum class PointerTheme(val displayName: String) {
    CLASSIC("Classic Arrow"),
    PRISM("Prism Glass"),
    DOT("Glowing Dot"),
    CUSTOM("Custom Accent")
}

data class PointerConfig(
    val enabled: Boolean = true,
    val theme: PointerTheme = PointerTheme.PRISM,
    val sizeDp: Float = 24f,
    val speedScale: Float = 1.2f,
    val sensitivity: Float = 1.0f,
    val acceleration: Boolean = true,
    val autoHideDelayMs: Long = 5000L,
    val trailEnabled: Boolean = true,
    @ColorInt val customColor: Int = 0xFF00FFFF.toInt()
)

/**
 * Transport-agnostic input packet contract for standard Android mice,
 * Bluetooth HID mice, and optional CARO TV Remote UDP/Wi-Fi air-mouse packets.
 */
data class CaroInputPacket(
    val dx: Float = 0f,
    val dy: Float = 0f,
    val scrollVertical: Float = 0f,
    val scrollHorizontal: Float = 0f,
    val primaryClick: Boolean = false,
    val secondaryClick: Boolean = false,
    val dragActive: Boolean? = null,
    val gesture: String? = null,
    val keyCodeName: String? = null
) {
    companion object {
        fun fromJson(raw: String): CaroInputPacket? {
            return runCatching {
                val obj = JSONObject(raw)
                CaroInputPacket(
                    dx = obj.optDouble("dx", 0.0).toFloat(),
                    dy = obj.optDouble("dy", 0.0).toFloat(),
                    scrollVertical = obj.optDouble("scrollV", 0.0).toFloat(),
                    scrollHorizontal = obj.optDouble("scrollH", 0.0).toFloat(),
                    primaryClick = obj.optBoolean("click", false),
                    secondaryClick = obj.optBoolean("rightClick", false),
                    dragActive = if (obj.has("drag")) obj.optBoolean("drag") else null,
                    gesture = obj.optString("gesture", "").ifBlank { null },
                    keyCodeName = obj.optString("key", "").ifBlank { null }
                )
            }.getOrNull()
        }
    }
}
