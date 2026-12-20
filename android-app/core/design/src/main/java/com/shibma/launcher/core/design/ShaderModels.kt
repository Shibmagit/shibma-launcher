package com.shibma.launcher.core.design

import org.json.JSONObject

/**
 * Real-life procedural OpenGL ES 2.0 fragment shader themes compatible with every Android TV
 * from Android 7.0 (Mali-450) through Android 15/16+ (4K Smart TVs).
 */
enum class ShaderTheme(
    val displayName: String,
    val subtitle: String,
    val primaryHex: Int,
    val secondaryHex: Int
) {
    OFF("Off (Wallpaper / Static)", "Uses inbuilt nature scenes, gradients, or your photo", 0xFF38BDF8.toInt(), 0xFFA855F7.toInt()),
    LIQUID_CAUSTICS("Liquid Caustics", "Sunlit ocean & pool light refraction ripples", 0xFF0EA5E9.toInt(), 0xFF2DD4BF.toInt()),
    AURORA_BOREALIS("Aurora Borealis", "Drifting emerald & violet northern lights over stars", 0xFF10B981.toInt(), 0xFF8B5CF6.toInt()),
    MOLTEN_SILK("Molten Silk", "Domain-warped liquid plasma waves that shift with focus", 0xFF38BDF8.toInt(), 0xFFEC4899.toInt()),
    RAIN_GLASS("Rain on Glass", "Soft raindrops streaming over fogged city bokeh glass", 0xFF60A5FA.toInt(), 0xFFF59E0B.toInt()),
    COSMIC_NEBULA("Cosmic Nebula", "Parallax galaxy dust clouds & drifting starlight", 0xFF6366F1.toInt(), 0xFFF472B6.toInt()),
    IRIDESCENT_FILM("Iridescent Film", "Thin-film rainbow soap/oil sheen on obsidian glass", 0xFF22D3EE.toInt(), 0xFFA855F7.toInt()),
    SUNSET_OCEAN("Sunset Ocean", "Reflective dusk water ripples & warm horizon shimmer", 0xFFF97316.toInt(), 0xFF6366F1.toInt()),
    HEARTH_EMBERS("Hearth Embers", "Cozy fireplace ambient glow with rising warm sparks", 0xFFEF4444.toInt(), 0xFFFBBF24.toInt())
}

enum class ShaderQuality(val displayName: String, val scaleOverride: Float?, val fpsCapOverride: Int?) {
    AUTO("Auto (Hardware Tier)", null, null),
    ECO("Eco (0.32× · 20 fps)", 0.32f, 20),
    BALANCED("Balanced (0.52× · 30 fps)", 0.52f, 30),
    CRISP("Crisp (0.78× · 60 fps)", 0.78f, 60)
}

enum class ShaderColorHarmony(val displayName: String) {
    THEME_PRESET("Shader Palette"),
    FOLLOW_FOCUS("Follow Focused App"),
    CUSTOM_ACCENT("Theme Accent")
}

data class ShaderConfig(
    val theme: ShaderTheme = ShaderTheme.OFF,
    val quality: ShaderQuality = ShaderQuality.AUTO,
    val colorHarmony: ShaderColorHarmony = ShaderColorHarmony.FOLLOW_FOCUS,
    val speed: Float = 1.0f,
    val intensity: Float = 0.85f,
    val fpsCapOverride: Int = 0, // 0 = auto from quality/tier, else 15 / 30 / 60
    val interactiveFocusLight: Boolean = true,
    val pauseBehindDrawers: Boolean = true
) {
    fun resolveRenderScale(tierDefaultScale: Float): Float =
        (quality.scaleOverride ?: tierDefaultScale).coerceIn(0.25f, 1.0f)

    fun resolveFpsCap(tierDefaultFps: Int): Int {
        if (fpsCapOverride in listOf(15, 24, 30, 60)) return fpsCapOverride
        return (quality.fpsCapOverride ?: tierDefaultFps).coerceIn(15, 60)
    }

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("theme", theme.name)
        put("quality", quality.name)
        put("colorHarmony", colorHarmony.name)
        put("speed", speed.toDouble())
        put("intensity", intensity.toDouble())
        put("fpsCapOverride", fpsCapOverride)
        put("interactiveFocusLight", interactiveFocusLight)
        put("pauseBehindDrawers", pauseBehindDrawers)
    }

    companion object {
        fun fromJsonObject(obj: JSONObject?): ShaderConfig {
            if (obj == null) return ShaderConfig()
            val theme = runCatching { ShaderTheme.valueOf(obj.optString("theme")) }.getOrDefault(ShaderTheme.OFF)
            val quality = runCatching { ShaderQuality.valueOf(obj.optString("quality")) }.getOrDefault(ShaderQuality.AUTO)
            val harmony = runCatching { ShaderColorHarmony.valueOf(obj.optString("colorHarmony")) }.getOrDefault(ShaderColorHarmony.FOLLOW_FOCUS)
            return ShaderConfig(
                theme = theme,
                quality = quality,
                colorHarmony = harmony,
                speed = obj.optDouble("speed", 1.0).toFloat().coerceIn(0.1f, 2.5f),
                intensity = obj.optDouble("intensity", 0.85).toFloat().coerceIn(0.2f, 1.5f),
                fpsCapOverride = obj.optInt("fpsCapOverride", 0),
                interactiveFocusLight = obj.optBoolean("interactiveFocusLight", true),
                pauseBehindDrawers = obj.optBoolean("pauseBehindDrawers", true)
            )
        }
    }
}
