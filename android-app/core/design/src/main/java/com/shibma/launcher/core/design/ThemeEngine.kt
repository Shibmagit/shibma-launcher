package com.shibma.launcher.core.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import androidx.annotation.ColorInt
import org.json.JSONObject

enum class GlassProfileMode(val displayName: String) {
    AUTO("Auto (Best for Device)"),
    LEGACY_CANVAS("Legacy Glass (7.1.2 Safe)"),
    ADVANCED_GPU("Advanced Glass (Android 12+)")
}

enum class GlassProfile {
    LEGACY_CANVAS,
    ADVANCED_GPU
}

enum class ThemePreset(val displayName: String, val subtitle: String) {
    SHIBMA_LIQUID_GLASS("Shibma Liquid Glass", "Translucent optical panels & prismatic edge dispersion"),
    FROST_GLASS_OS("Glass OS", "Optional floating left rail, status pill, Now Playing dock & bento Control Center"),
    AURORA_GLASS("Aurora Glass", "Emerald & violet glacial glass tuned for live northern shaders"),
    CINEMA_AMBER("Cinema Amber", "Warm theatre gold & deep espresso glass for evening movies"),
    FROSTED_OBSIDIAN("Frosted Obsidian", "High-contrast smoked slate glass with crisp silver optics"),
    SHIBMA_MINIMAL("Shibma Minimal", "Flat clean surfaces & ultra-fast D-pad navigation"),
    GOOGLE_TV("Google TV Inspired", "Rounded cards & modern slate accents"),
    APPLE_TV("Apple TV Inspired", "Large icons & minimalist theatrical spacing"),
    CYBERPUNK("Cyberpunk", "Neon magenta/cyan highlights & glowing focus edges"),
    AMOLED_DARK("AMOLED Dark", "Pure black OLED contrast & minimal GPU draw")
}

enum class IconShapePreset(val displayName: String, val cornerDp: Float) {
    SHARP("Sharp", 8f),
    ROUNDED("Rounded", 18f),
    SQUIRCLE("Squircle", 24f),
    CIRCLE("Pill / Circle", 40f)
}

enum class FontChoice(val displayName: String) {
    DEFAULT_SANS("System Sans"),
    CLEAN_LIGHT("Sans Light"),
    MONOSPACE("Monospace"),
    SERIF("Editorial Serif"),
    CONDENSED("TV Condensed");

    fun toTypeface(): Typeface = when (this) {
        DEFAULT_SANS -> Typeface.SANS_SERIF
        CLEAN_LIGHT -> Typeface.create("sans-serif-light", Typeface.NORMAL)
        MONOSPACE -> Typeface.MONOSPACE
        SERIF -> Typeface.SERIF
        CONDENSED -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
    }
}

enum class WallpaperStyle(val displayName: String) {
    ALPINE_TWILIGHT("Alpine Peaks"),
    AURORA_FOREST("Northern Lights"),
    OCEAN_HORIZON("Pacific Horizon"),
    DESERT_NIGHT("Canyon Stars"),
    PHOTO_ALPINE_LAKE("Misty Alps"),
    PHOTO_REDWOOD_FOREST("Emerald Forest"),
    PHOTO_WATERFALL("Hidden Falls"),
    PHOTO_SAVANNA_DUSK("Savanna Dusk"),
    PHOTO_SNOW_LEOPARD("Snow Leopard"),
    PHOTO_BENGAL_TIGER("Bengal Tiger"),
    PHOTO_FOREST_STAG("Forest Stag"),
    PHOTO_HUMPBACK_WHALE("Humpback Whale"),
    AMBIENT_ORBS("Luminous Orbs"),
    AURORA_WAVE("Aurora Horizon"),
    CYBER_GRID("Prismatic Grid"),
    DEEP_OBSIDIAN("Pure Dark Canvas"),
    CUSTOM_IMAGE("Custom Image");

    val isNatureScene: Boolean
        get() = this == ALPINE_TWILIGHT || this == AURORA_FOREST || this == OCEAN_HORIZON || this == DESERT_NIGHT

    val isStockNaturePhoto: Boolean
        get() = this == PHOTO_ALPINE_LAKE || this == PHOTO_REDWOOD_FOREST || this == PHOTO_WATERFALL || this == PHOTO_SAVANNA_DUSK

    val isStockWildlifePhoto: Boolean
        get() = this == PHOTO_SNOW_LEOPARD || this == PHOTO_BENGAL_TIGER || this == PHOTO_FOREST_STAG || this == PHOTO_HUMPBACK_WHALE

    val isStockPhoto: Boolean
        get() = isStockNaturePhoto || isStockWildlifePhoto
}

data class GlassConfig(
    val profileMode: GlassProfileMode = GlassProfileMode.AUTO,
    val profile: GlassProfile = GlassProfile.LEGACY_CANVAS,
    val transparency: Float = 0.30f,
    val blurRadiusDp: Float = 10f,
    val refractionIntensity: Float = 1.0f,
    val chromaticDispersion: Float = 1.0f,
    val edgeBrightness: Float = 0.90f,
    val reflectionIntensity: Float = 0.78f,
    val fresnelIntensity: Float = 0.95f,
    val glassThickness: Float = 1.05f,
    val ambientGlow: Float = 0.65f,
    val highlightSpeed: Float = 1.0f,
    val cornerIllumination: Float = 0.90f,
    @ColorInt val glassTintColor: Int = 0x44101624,
    val adaptiveWallpaperTint: Boolean = true
)

data class ThemeConfig(
    val preset: ThemePreset = ThemePreset.SHIBMA_LIQUID_GLASS,
    val isDark: Boolean = true,
    @ColorInt val customAccentColor: Int? = null,
    val iconShape: IconShapePreset = IconShapePreset.SQUIRCLE,
    val fontChoice: FontChoice = FontChoice.DEFAULT_SANS,
    val wallpaperStyle: WallpaperStyle = WallpaperStyle.PHOTO_ALPINE_LAKE,
    val customWallpaperUri: String? = null,
    val backgroundDimAlpha: Float = 0.24f,
    val animationSpeed: Float = 1.0f,
    val focusBorderWidthDp: Float = 2.4f,
    val reduceMotion: Boolean = false,
    val parallaxTilt: Boolean = true,
    val tilt3DEnabled: Boolean = true,
    val glass: GlassConfig = GlassConfig(),
    val shader: ShaderConfig = ShaderConfig()
) {
    fun toJson(): String {
        val root = JSONObject()
        root.put("preset", preset.name)
        root.put("isDark", isDark)
        if (customAccentColor != null) root.put("customAccentColor", customAccentColor)
        root.put("iconShape", iconShape.name)
        root.put("fontChoice", fontChoice.name)
        root.put("wallpaperStyle", wallpaperStyle.name)
        if (customWallpaperUri != null) root.put("customWallpaperUri", customWallpaperUri)
        root.put("backgroundDimAlpha", backgroundDimAlpha.toDouble())
        root.put("animationSpeed", animationSpeed.toDouble())
        root.put("focusBorderWidthDp", focusBorderWidthDp.toDouble())
        root.put("reduceMotion", reduceMotion)
        root.put("parallaxTilt", parallaxTilt)
        root.put("tilt3DEnabled", tilt3DEnabled)

        val g = JSONObject()
        g.put("profileMode", glass.profileMode.name)
        g.put("transparency", glass.transparency.toDouble())
        g.put("blurRadiusDp", glass.blurRadiusDp.toDouble())
        g.put("refractionIntensity", glass.refractionIntensity.toDouble())
        g.put("chromaticDispersion", glass.chromaticDispersion.toDouble())
        g.put("edgeBrightness", glass.edgeBrightness.toDouble())
        g.put("reflectionIntensity", glass.reflectionIntensity.toDouble())
        g.put("fresnelIntensity", glass.fresnelIntensity.toDouble())
        g.put("glassThickness", glass.glassThickness.toDouble())
        g.put("ambientGlow", glass.ambientGlow.toDouble())
        g.put("highlightSpeed", glass.highlightSpeed.toDouble())
        g.put("cornerIllumination", glass.cornerIllumination.toDouble())
        g.put("glassTintColor", glass.glassTintColor)
        g.put("adaptiveWallpaperTint", glass.adaptiveWallpaperTint)
        root.put("glass", g)
        root.put("shader", shader.toJsonObject())
        return root.toString(2)
    }

    companion object {
        fun fromJson(raw: String): ThemeConfig {
            val root = JSONObject(raw)
            val g = root.optJSONObject("glass")
            val preset = enumOrDefault(root.optString("preset"), ThemePreset.SHIBMA_LIQUID_GLASS)
            val shape = enumOrDefault(root.optString("iconShape"), IconShapePreset.ROUNDED)
            val font = enumOrDefault(root.optString("fontChoice"), FontChoice.DEFAULT_SANS)
            val wp = enumOrDefault(root.optString("wallpaperStyle"), WallpaperStyle.PHOTO_ALPINE_LAKE)
            val accent = if (root.has("customAccentColor") && !root.isNull("customAccentColor")) {
                root.getInt("customAccentColor")
            } else {
                null
            }
            val parsedGlass = if (g != null) {
                GlassConfig(
                    profileMode = enumOrDefault(g.optString("profileMode"), GlassProfileMode.AUTO),
                    transparency = g.optDouble("transparency", 0.30).toFloat().coerceIn(0.08f, 0.85f),
                    blurRadiusDp = g.optDouble("blurRadiusDp", 10.0).toFloat().coerceIn(0f, 24f),
                    refractionIntensity = g.optDouble("refractionIntensity", 1.0).toFloat().coerceIn(0f, 2f),
                    chromaticDispersion = g.optDouble("chromaticDispersion", 1.0).toFloat().coerceIn(0f, 2f),
                    edgeBrightness = g.optDouble("edgeBrightness", 0.90).toFloat().coerceIn(0f, 1.5f),
                    reflectionIntensity = g.optDouble("reflectionIntensity", 0.78).toFloat().coerceIn(0f, 1.5f),
                    fresnelIntensity = g.optDouble("fresnelIntensity", 0.95).toFloat().coerceIn(0f, 1.5f),
                    glassThickness = g.optDouble("glassThickness", 1.05).toFloat().coerceIn(0.6f, 2f),
                    ambientGlow = g.optDouble("ambientGlow", 0.65).toFloat().coerceIn(0f, 1.5f),
                    highlightSpeed = g.optDouble("highlightSpeed", 1.0).toFloat().coerceIn(0f, 2f),
                    cornerIllumination = g.optDouble("cornerIllumination", 0.90).toFloat().coerceIn(0f, 1.5f),
                    glassTintColor = g.optInt("glassTintColor", 0x44101624),
                    adaptiveWallpaperTint = g.optBoolean("adaptiveWallpaperTint", true)
                )
            } else {
                GlassConfig()
            }
            return ThemeConfig(
                preset = preset,
                isDark = root.optBoolean("isDark", true),
                customAccentColor = accent,
                iconShape = shape,
                fontChoice = font,
                wallpaperStyle = wp,
                customWallpaperUri = root.optString("customWallpaperUri", "").ifBlank { null },
                backgroundDimAlpha = root.optDouble("backgroundDimAlpha", 0.24).toFloat().coerceIn(0f, 0.85f),
                animationSpeed = root.optDouble("animationSpeed", 1.0).toFloat().coerceIn(0f, 2f),
                focusBorderWidthDp = root.optDouble("focusBorderWidthDp", 2.4).toFloat().coerceIn(1f, 4.5f),
                reduceMotion = root.optBoolean("reduceMotion", false),
                parallaxTilt = root.optBoolean("parallaxTilt", true),
                tilt3DEnabled = root.optBoolean("tilt3DEnabled", true),
                glass = parsedGlass,
                shader = ShaderConfig.fromJsonObject(root.optJSONObject("shader"))
            )
        }

        private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, fallback: E): E {
            if (name.isNullOrBlank()) return fallback
            return runCatching { enumValueOf<E>(name) }.getOrDefault(fallback)
        }
    }
}

data class ThemeTokens(
    val preset: ThemePreset,
    val isDark: Boolean,
    @ColorInt val backgroundColor: Int,
    @ColorInt val surfaceColor: Int,
    @ColorInt val focusedSurfaceColor: Int,
    @ColorInt val accentColor: Int,
    @ColorInt val secondaryAccentColor: Int,
    @ColorInt val primaryTextColor: Int,
    @ColorInt val secondaryTextColor: Int,
    val cornerRadiusDp: Float,
    val focusBorderWidthDp: Float,
    val fontChoice: FontChoice,
    val wallpaperStyle: WallpaperStyle,
    val customWallpaperUri: String?,
    val backgroundDimAlpha: Float,
    val animationSpeed: Float,
    val reduceMotion: Boolean,
    val parallaxTilt: Boolean,
    val lowRamMode: Boolean,
    val glass: GlassConfig,
    val shader: ShaderConfig = ShaderConfig(),
    val tilt3DEnabled: Boolean = true
) {
    val fontTypeface: Typeface
        get() = fontChoice.toTypeface()
}

object AccentSwatches {
    val ALL = listOf(
        "Shibma Sky" to 0xFF38BDF8.toInt(),
        "Prism Violet" to 0xFFA855F7.toInt(),
        "Apple Blue" to 0xFF0A84FF.toInt(),
        "Emerald" to 0xFF10B981.toInt(),
        "Cyber Neon" to 0xFF00F5D4.toInt(),
        "Crimson" to 0xFFF43F5E.toInt(),
        "Amber Gold" to 0xFFF59E0B.toInt(),
        "Pure Ice" to 0xFFE2E8F0.toInt()
    )
}

object ThemeEngine {

    fun resolve(
        preset: ThemePreset = ThemePreset.SHIBMA_LIQUID_GLASS,
        isDark: Boolean = true,
        @ColorInt customAccent: Int? = null,
        apiLevel: Int = Build.VERSION.SDK_INT,
        lowRamMode: Boolean = false
    ): ThemeTokens = resolve(
        config = ThemeConfig(preset = preset, isDark = isDark, customAccentColor = customAccent),
        wallpaperDominantColor = null,
        apiLevel = apiLevel,
        lowRamMode = lowRamMode
    )

    fun resolve(
        config: ThemeConfig,
        @ColorInt wallpaperDominantColor: Int? = null,
        apiLevel: Int = Build.VERSION.SDK_INT,
        lowRamMode: Boolean = false
    ): ThemeTokens {
        val requestedProfile = when (config.glass.profileMode) {
            GlassProfileMode.AUTO ->
                if (!lowRamMode && apiLevel >= Build.VERSION_CODES.S) GlassProfile.ADVANCED_GPU
                else GlassProfile.LEGACY_CANVAS
            GlassProfileMode.LEGACY_CANVAS -> GlassProfile.LEGACY_CANVAS
            GlassProfileMode.ADVANCED_GPU ->
                if (apiLevel >= Build.VERSION_CODES.S) GlassProfile.ADVANCED_GPU
                else GlassProfile.LEGACY_CANVAS
        }

        val effectiveGlass = if (lowRamMode) {
            config.glass.copy(
                profile = GlassProfile.LEGACY_CANVAS,
                blurRadiusDp = 0f,
                highlightSpeed = 0f,
                ambientGlow = (config.glass.ambientGlow * 0.4f).coerceAtMost(0.35f)
            )
        } else {
            config.glass.copy(profile = requestedProfile)
        }

        val adaptiveAccent = if (effectiveGlass.adaptiveWallpaperTint && wallpaperDominantColor != null) {
            blendArgbInt(
                config.customAccentColor ?: defaultAccentFor(config.preset),
                wallpaperDominantColor,
                0.35f
            )
        } else {
            config.customAccentColor ?: defaultAccentFor(config.preset)
        }

        val resolvedAnimSpeed = when {
            config.reduceMotion -> 0f
            lowRamMode -> config.animationSpeed.coerceIn(0.6f, 1.15f)
            else -> config.animationSpeed
        }
        val enableParallax = !config.reduceMotion && config.parallaxTilt

        val surfaceAlpha = ((1f - effectiveGlass.transparency).coerceIn(0.18f, 0.92f) * 204f).toInt()
        val focusedAlpha = (surfaceAlpha + 48).coerceAtMost(244)

        val baseGlassTint = if (effectiveGlass.adaptiveWallpaperTint && wallpaperDominantColor != null) {
            blendArgbInt(effectiveGlass.glassTintColor, wallpaperDominantColor, 0.28f)
        } else {
            effectiveGlass.glassTintColor
        }

        val baseSurfaceDark = blendArgbInt(0xFF0C1220.toInt(), baseGlassTint, 0.45f)
        val rBase = (baseSurfaceDark ushr 16) and 0xFF
        val gBase = (baseSurfaceDark ushr 8) and 0xFF
        val bBase = baseSurfaceDark and 0xFF
        val glassSurfaceDark = argbInt(surfaceAlpha, rBase, gBase, bBase)
        val glassFocusedDark = argbInt(
            focusedAlpha,
            (rBase + 22).coerceAtMost(255),
            (gBase + 26).coerceAtMost(255),
            (bBase + 38).coerceAtMost(255)
        )

        return when (config.preset) {
            ThemePreset.SHIBMA_LIQUID_GLASS -> ThemeTokens(
                preset = config.preset,
                isDark = config.isDark,
                backgroundColor = if (config.isDark) 0xFF050812.toInt() else 0xFFEAF0FA.toInt(),
                surfaceColor = if (config.isDark) glassSurfaceDark else 0xBDFFFFFF.toInt(),
                focusedSurfaceColor = if (config.isDark) glassFocusedDark else 0xF0FFFFFF.toInt(),
                accentColor = adaptiveAccent,
                secondaryAccentColor = 0xFFA855F7.toInt(),
                primaryTextColor = if (config.isDark) 0xFFF8FAFC.toInt() else 0xFF0F172A.toInt(),
                secondaryTextColor = if (config.isDark) 0xFFCBD5E1.toInt() else 0xFF475569.toInt(),
                cornerRadiusDp = config.iconShape.cornerDp,
                focusBorderWidthDp = config.focusBorderWidthDp,
                fontChoice = config.fontChoice,
                wallpaperStyle = config.wallpaperStyle,
                customWallpaperUri = config.customWallpaperUri,
                backgroundDimAlpha = config.backgroundDimAlpha,
                animationSpeed = resolvedAnimSpeed,
                reduceMotion = config.reduceMotion,
                parallaxTilt = enableParallax,
                lowRamMode = lowRamMode,
                glass = effectiveGlass,
                shader = config.shader,
                tilt3DEnabled = config.tilt3DEnabled && !lowRamMode
            )

            ThemePreset.FROST_GLASS_OS -> ThemeTokens(
                preset = config.preset,
                isDark = config.isDark,
                backgroundColor = if (config.isDark) 0xFF0A1426.toInt() else 0xFFE6EEF9.toInt(),
                surfaceColor = if (config.isDark) 0x622B3648 else 0xC4FFFFFF.toInt(),
                focusedSurfaceColor = if (config.isDark) 0xB846546C.toInt() else 0xF5FFFFFF.toInt(),
                accentColor = config.customAccentColor ?: 0xFF2F8CFF.toInt(),
                secondaryAccentColor = 0xFF60A5FA.toInt(),
                primaryTextColor = if (config.isDark) 0xFFF8FAFC.toInt() else 0xFF0F172A.toInt(),
                secondaryTextColor = if (config.isDark) 0xFFD0DAE8.toInt() else 0xFF475569.toInt(),
                cornerRadiusDp = config.iconShape.cornerDp.coerceAtLeast(18f),
                focusBorderWidthDp = config.focusBorderWidthDp,
                fontChoice = config.fontChoice,
                wallpaperStyle = config.wallpaperStyle,
                customWallpaperUri = config.customWallpaperUri,
                backgroundDimAlpha = config.backgroundDimAlpha,
                animationSpeed = resolvedAnimSpeed,
                reduceMotion = config.reduceMotion,
                parallaxTilt = enableParallax,
                lowRamMode = lowRamMode,
                glass = effectiveGlass.copy(
                    transparency = effectiveGlass.transparency.coerceIn(0.32f, 0.65f),
                    chromaticDispersion = (effectiveGlass.chromaticDispersion * 0.45f),
                    edgeBrightness = effectiveGlass.edgeBrightness.coerceAtLeast(0.85f)
                ),
                shader = config.shader,
                tilt3DEnabled = config.tilt3DEnabled && !lowRamMode
            )

            ThemePreset.AURORA_GLASS -> ThemeTokens(
                preset = config.preset,
                isDark = config.isDark,
                backgroundColor = if (config.isDark) 0xFF040D0E.toInt() else 0xFFEAF7F5.toInt(),
                surfaceColor = if (config.isDark) 0x6E0B1E24 else 0xC4FFFFFF.toInt(),
                focusedSurfaceColor = if (config.isDark) 0xC213303B.toInt() else 0xF5FFFFFF.toInt(),
                accentColor = config.customAccentColor ?: 0xFF10B981.toInt(),
                secondaryAccentColor = 0xFF8B5CF6.toInt(),
                primaryTextColor = if (config.isDark) 0xFFF0FDF9.toInt() else 0xFF0C2320.toInt(),
                secondaryTextColor = if (config.isDark) 0xFF99D5C9.toInt() else 0xFF3E665F.toInt(),
                cornerRadiusDp = config.iconShape.cornerDp,
                focusBorderWidthDp = config.focusBorderWidthDp,
                fontChoice = config.fontChoice,
                wallpaperStyle = config.wallpaperStyle,
                customWallpaperUri = config.customWallpaperUri,
                backgroundDimAlpha = config.backgroundDimAlpha,
                animationSpeed = resolvedAnimSpeed,
                reduceMotion = config.reduceMotion,
                parallaxTilt = enableParallax,
                lowRamMode = lowRamMode,
                glass = effectiveGlass.copy(chromaticDispersion = (effectiveGlass.chromaticDispersion * 1.2f).coerceAtMost(2f)),
                shader = config.shader,
                tilt3DEnabled = config.tilt3DEnabled && !lowRamMode
            )

            ThemePreset.CINEMA_AMBER -> ThemeTokens(
                preset = config.preset,
                isDark = true,
                backgroundColor = 0xFF0C0705.toInt(),
                surfaceColor = 0x7A1C120D,
                focusedSurfaceColor = 0xCC301E15.toInt(),
                accentColor = config.customAccentColor ?: 0xFFF59E0B.toInt(),
                secondaryAccentColor = 0xFFEF4444.toInt(),
                primaryTextColor = 0xFFFFFBEB.toInt(),
                secondaryTextColor = 0xFFD6B9A5.toInt(),
                cornerRadiusDp = config.iconShape.cornerDp,
                focusBorderWidthDp = config.focusBorderWidthDp,
                fontChoice = config.fontChoice,
                wallpaperStyle = config.wallpaperStyle,
                customWallpaperUri = config.customWallpaperUri,
                backgroundDimAlpha = config.backgroundDimAlpha,
                animationSpeed = resolvedAnimSpeed,
                reduceMotion = config.reduceMotion,
                parallaxTilt = enableParallax,
                lowRamMode = lowRamMode,
                glass = effectiveGlass,
                shader = config.shader,
                tilt3DEnabled = config.tilt3DEnabled && !lowRamMode
            )

            ThemePreset.FROSTED_OBSIDIAN -> ThemeTokens(
                preset = config.preset,
                isDark = config.isDark,
                backgroundColor = if (config.isDark) 0xFF07090D.toInt() else 0xFFF1F5F9.toInt(),
                surfaceColor = if (config.isDark) 0x78151921 else 0xCCFFFFFF.toInt(),
                focusedSurfaceColor = if (config.isDark) 0xD4232A36.toInt() else 0xFFFFFFFF.toInt(),
                accentColor = config.customAccentColor ?: 0xFFE2E8F0.toInt(),
                secondaryAccentColor = 0xFF94A3B8.toInt(),
                primaryTextColor = if (config.isDark) 0xFFF8FAFC.toInt() else 0xFF0F172A.toInt(),
                secondaryTextColor = if (config.isDark) 0xFF94A3B8.toInt() else 0xFF475569.toInt(),
                cornerRadiusDp = config.iconShape.cornerDp,
                focusBorderWidthDp = config.focusBorderWidthDp,
                fontChoice = config.fontChoice,
                wallpaperStyle = config.wallpaperStyle,
                customWallpaperUri = config.customWallpaperUri,
                backgroundDimAlpha = config.backgroundDimAlpha,
                animationSpeed = resolvedAnimSpeed,
                reduceMotion = config.reduceMotion,
                parallaxTilt = enableParallax,
                lowRamMode = lowRamMode,
                glass = effectiveGlass,
                shader = config.shader,
                tilt3DEnabled = config.tilt3DEnabled && !lowRamMode
            )

            ThemePreset.SHIBMA_MINIMAL -> ThemeTokens(
                preset = config.preset,
                isDark = config.isDark,
                backgroundColor = if (config.isDark) 0xFF0B0E15.toInt() else 0xFFF5F7FB.toInt(),
                surfaceColor = if (config.isDark) 0xE6171C28.toInt() else 0xFFFFFFFF.toInt(),
                focusedSurfaceColor = if (config.isDark) 0xFF252E42.toInt() else 0xFFE4ECF8.toInt(),
                accentColor = adaptiveAccent,
                secondaryAccentColor = 0xFF34D399.toInt(),
                primaryTextColor = if (config.isDark) 0xFFF1F5F9.toInt() else 0xFF0F172A.toInt(),
                secondaryTextColor = if (config.isDark) 0xFF94A3B8.toInt() else 0xFF475569.toInt(),
                cornerRadiusDp = config.iconShape.cornerDp,
                focusBorderWidthDp = config.focusBorderWidthDp,
                fontChoice = config.fontChoice,
                wallpaperStyle = config.wallpaperStyle,
                customWallpaperUri = config.customWallpaperUri,
                backgroundDimAlpha = config.backgroundDimAlpha,
                animationSpeed = resolvedAnimSpeed,
                reduceMotion = config.reduceMotion,
                parallaxTilt = enableParallax,
                lowRamMode = lowRamMode,
                glass = effectiveGlass.copy(
                    profile = GlassProfile.LEGACY_CANVAS,
                    chromaticDispersion = (effectiveGlass.chromaticDispersion * 0.30f),
                    reflectionIntensity = (effectiveGlass.reflectionIntensity * 0.35f)
                )
            )

            ThemePreset.GOOGLE_TV -> ThemeTokens(
                preset = config.preset,
                isDark = true,
                backgroundColor = 0xFF0D121E.toInt(),
                surfaceColor = 0xD91B2336.toInt(),
                focusedSurfaceColor = 0xFF293654.toInt(),
                accentColor = config.customAccentColor ?: 0xFF8AB4F8.toInt(),
                secondaryAccentColor = 0xFFC58AF9.toInt(),
                primaryTextColor = 0xFFF1F3F4.toInt(),
                secondaryTextColor = 0xFFBDC1C6.toInt(),
                cornerRadiusDp = config.iconShape.cornerDp,
                focusBorderWidthDp = config.focusBorderWidthDp,
                fontChoice = config.fontChoice,
                wallpaperStyle = config.wallpaperStyle,
                customWallpaperUri = config.customWallpaperUri,
                backgroundDimAlpha = config.backgroundDimAlpha,
                animationSpeed = resolvedAnimSpeed,
                reduceMotion = config.reduceMotion,
                parallaxTilt = enableParallax,
                lowRamMode = lowRamMode,
                glass = effectiveGlass.copy(chromaticDispersion = effectiveGlass.chromaticDispersion * 0.45f)
            )

            ThemePreset.APPLE_TV -> ThemeTokens(
                preset = config.preset,
                isDark = config.isDark,
                backgroundColor = if (config.isDark) 0xFF06070B.toInt() else 0xFFF2F2F7.toInt(),
                surfaceColor = if (config.isDark) glassSurfaceDark else 0xD4FFFFFF.toInt(),
                focusedSurfaceColor = if (config.isDark) glassFocusedDark else 0xFFFFFFFF.toInt(),
                accentColor = config.customAccentColor ?: 0xFF0A84FF.toInt(),
                secondaryAccentColor = 0xFF5E5CE6.toInt(),
                primaryTextColor = if (config.isDark) 0xFFFFFFFF.toInt() else 0xFF1C1C1E.toInt(),
                secondaryTextColor = if (config.isDark) 0xFFAEAEB2.toInt() else 0xFF636366.toInt(),
                cornerRadiusDp = config.iconShape.cornerDp.coerceAtLeast(20f),
                focusBorderWidthDp = config.focusBorderWidthDp,
                fontChoice = config.fontChoice,
                wallpaperStyle = config.wallpaperStyle,
                customWallpaperUri = config.customWallpaperUri,
                backgroundDimAlpha = config.backgroundDimAlpha,
                animationSpeed = resolvedAnimSpeed,
                reduceMotion = config.reduceMotion,
                parallaxTilt = enableParallax,
                lowRamMode = lowRamMode,
                glass = effectiveGlass
            )

            ThemePreset.CYBERPUNK -> ThemeTokens(
                preset = config.preset,
                isDark = true,
                backgroundColor = 0xFF070414.toInt(),
                surfaceColor = 0x6B180E32,
                focusedSurfaceColor = 0xBA2A1858.toInt(),
                accentColor = config.customAccentColor ?: 0xFF00F5D4.toInt(),
                secondaryAccentColor = 0xFFFF2A85.toInt(),
                primaryTextColor = 0xFFFDF4FF.toInt(),
                secondaryTextColor = 0xFFD8B4FE.toInt(),
                cornerRadiusDp = config.iconShape.cornerDp,
                focusBorderWidthDp = config.focusBorderWidthDp,
                fontChoice = config.fontChoice,
                wallpaperStyle = config.wallpaperStyle,
                customWallpaperUri = config.customWallpaperUri,
                backgroundDimAlpha = config.backgroundDimAlpha,
                animationSpeed = resolvedAnimSpeed,
                reduceMotion = config.reduceMotion,
                parallaxTilt = enableParallax,
                lowRamMode = lowRamMode,
                glass = effectiveGlass.copy(
                    chromaticDispersion = (effectiveGlass.chromaticDispersion * 1.4f).coerceAtMost(2f),
                    edgeBrightness = 1.15f
                )
            )

            ThemePreset.AMOLED_DARK -> ThemeTokens(
                preset = config.preset,
                isDark = true,
                backgroundColor = 0xFF000000.toInt(),
                surfaceColor = 0xD00B0B10.toInt(),
                focusedSurfaceColor = 0xFF181822.toInt(),
                accentColor = adaptiveAccent,
                secondaryAccentColor = 0xFF818CF8.toInt(),
                primaryTextColor = 0xFFFFFFFF.toInt(),
                secondaryTextColor = 0xFFA1A1AA.toInt(),
                cornerRadiusDp = config.iconShape.cornerDp,
                focusBorderWidthDp = config.focusBorderWidthDp,
                fontChoice = config.fontChoice,
                wallpaperStyle = config.wallpaperStyle,
                customWallpaperUri = config.customWallpaperUri,
                backgroundDimAlpha = config.backgroundDimAlpha,
                animationSpeed = resolvedAnimSpeed,
                reduceMotion = config.reduceMotion,
                parallaxTilt = enableParallax,
                lowRamMode = lowRamMode,
                glass = effectiveGlass.copy(
                    profile = GlassProfile.LEGACY_CANVAS,
                    ambientGlow = 0.25f
                )
            )
        }
    }

    private fun argbInt(a: Int, r: Int, g: Int, b: Int): Int =
        ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun blendArgbInt(color1: Int, color2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val a = (((color1 ushr 24) and 0xFF) * inv + ((color2 ushr 24) and 0xFF) * ratio).toInt()
        val r = (((color1 ushr 16) and 0xFF) * inv + ((color2 ushr 16) and 0xFF) * ratio).toInt()
        val g = (((color1 ushr 8) and 0xFF) * inv + ((color2 ushr 8) and 0xFF) * ratio).toInt()
        val b = ((color1 and 0xFF) * inv + (color2 and 0xFF) * ratio).toInt()
        return argbInt(a, r, g, b)
    }

    private fun defaultAccentFor(preset: ThemePreset): Int = when (preset) {
        ThemePreset.SHIBMA_LIQUID_GLASS -> 0xFF38BDF8.toInt()
        ThemePreset.FROST_GLASS_OS -> 0xFF2F8CFF.toInt()
        ThemePreset.AURORA_GLASS -> 0xFF10B981.toInt()
        ThemePreset.CINEMA_AMBER -> 0xFFF59E0B.toInt()
        ThemePreset.FROSTED_OBSIDIAN -> 0xFFE2E8F0.toInt()
        ThemePreset.SHIBMA_MINIMAL -> 0xFF60A5FA.toInt()
        ThemePreset.GOOGLE_TV -> 0xFF8AB4F8.toInt()
        ThemePreset.APPLE_TV -> 0xFF0A84FF.toInt()
        ThemePreset.CYBERPUNK -> 0xFF00F5D4.toInt()
        ThemePreset.AMOLED_DARK -> 0xFF38BDF8.toInt()
    }
}

object WallpaperDecoder {
    fun stockDrawableRes(style: WallpaperStyle): Int? = when (style) {
        WallpaperStyle.PHOTO_ALPINE_LAKE -> R.drawable.wp_nature_alps
        WallpaperStyle.PHOTO_REDWOOD_FOREST -> R.drawable.wp_nature_forest
        WallpaperStyle.PHOTO_WATERFALL -> R.drawable.wp_nature_waterfall
        WallpaperStyle.PHOTO_SAVANNA_DUSK -> R.drawable.wp_nature_savanna
        WallpaperStyle.PHOTO_SNOW_LEOPARD -> R.drawable.wp_wildlife_snow_leopard
        WallpaperStyle.PHOTO_BENGAL_TIGER -> R.drawable.wp_wildlife_tiger
        WallpaperStyle.PHOTO_FOREST_STAG -> R.drawable.wp_wildlife_stag
        WallpaperStyle.PHOTO_HUMPBACK_WHALE -> R.drawable.wp_wildlife_whale
        else -> null
    }

    fun decodeForTheme(
        context: Context,
        config: ThemeConfig,
        reqWidth: Int = 1280,
        reqHeight: Int = 720
    ): Bitmap? = when {
        config.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && !config.customWallpaperUri.isNullOrBlank() ->
            decodeSampled(context, config.customWallpaperUri, reqWidth, reqHeight)
        config.wallpaperStyle.isStockPhoto ->
            decodeStockWallpaper(context, config.wallpaperStyle, reqWidth, reqHeight)
        else -> null
    }

    fun decodeStockWallpaper(
        context: Context,
        style: WallpaperStyle,
        reqWidth: Int = 1280,
        reqHeight: Int = 720
    ): Bitmap? {
        val resId = stockDrawableRes(style) ?: return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, resId, bounds)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth.coerceAtLeast(1), bounds.outHeight.coerceAtLeast(1), reqWidth, reqHeight)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeResource(context.resources, resId, opts)
        }.getOrNull()
    }

    fun decodeSampled(context: Context, uriString: String, reqWidth: Int = 1280, reqHeight: Int = 720): Bitmap? {
        val uri = Uri.parse(uriString)
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqWidth, reqHeight)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

    fun extractDominantColor(bitmap: Bitmap): Int {
        val stepX = (bitmap.width / 12).coerceAtLeast(1)
        val stepY = (bitmap.height / 8).coerceAtLeast(1)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        var x = 0
        while (x < bitmap.width) {
            var y = 0
            while (y < bitmap.height) {
                val p = bitmap.getPixel(x, y)
                rSum += Color.red(p)
                gSum += Color.green(p)
                bSum += Color.blue(p)
                count++
                y += stepY
            }
            x += stepX
        }
        if (count == 0L) return 0xFF38BDF8.toInt()
        return Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
    }

    private fun openStream(context: Context, uri: Uri) =
        if (uri.scheme == "file" && uri.path != null) {
            java.io.File(uri.path!!).takeIf { it.exists() }?.inputStream()
        } else {
            context.contentResolver.openInputStream(uri)
        }

    private fun computeInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
