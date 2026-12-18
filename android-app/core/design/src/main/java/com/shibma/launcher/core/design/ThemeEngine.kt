package com.shibma.launcher.core.design

import android.graphics.Color
import android.os.Build
import androidx.annotation.ColorInt

enum class GlassProfile {
    LEGACY_CANVAS,
    ADVANCED_GPU
}

enum class ThemePreset(val displayName: String, val subtitle: String) {
    SHIBMA_LIQUID_GLASS("Shibma Liquid Glass", "Translucent optical panels & prismatic edge dispersion"),
    SHIBMA_MINIMAL("Shibma Minimal", "Flat clean surfaces & ultra-fast D-pad navigation"),
    GOOGLE_TV("Google TV Inspired", "Rounded cards & modern slate accents"),
    APPLE_TV("Apple TV Inspired", "Large icons & minimalist theatrical spacing"),
    CYBERPUNK("Cyberpunk", "Neon magenta/cyan highlights & glowing focus edges"),
    AMOLED_DARK("AMOLED Dark", "Pure black OLED contrast & minimal GPU draw")
}

data class GlassConfig(
    val profile: GlassProfile = GlassProfile.LEGACY_CANVAS,
    val transparency: Float = 0.28f,
    val blurRadiusDp: Float = 10f,
    val refractionIntensity: Float = 1.0f,
    val chromaticDispersion: Float = 1.0f,
    val edgeBrightness: Float = 0.85f,
    val reflectionIntensity: Float = 0.70f,
    val fresnelIntensity: Float = 0.90f,
    val glassThickness: Float = 1.0f,
    val ambientGlow: Float = 0.55f,
    val highlightSpeed: Float = 1.0f,
    val cornerIllumination: Float = 0.85f,
    @ColorInt val glassTintColor: Int = Color.argb(64, 20, 26, 40)
) {
    companion object {
        fun forHardware(apiLevel: Int, lowRamMode: Boolean): GlassConfig {
            val useAdvanced = !lowRamMode && apiLevel >= Build.VERSION_CODES.S
            return if (lowRamMode) {
                GlassConfig(
                    profile = GlassProfile.LEGACY_CANVAS,
                    transparency = 0.34f,
                    blurRadiusDp = 0f,
                    refractionIntensity = 0.45f,
                    chromaticDispersion = 0.65f,
                    edgeBrightness = 0.72f,
                    reflectionIntensity = 0.35f,
                    fresnelIntensity = 0.75f,
                    ambientGlow = 0.25f,
                    highlightSpeed = 0f
                )
            } else {
                GlassConfig(
                    profile = if (useAdvanced) GlassProfile.ADVANCED_GPU else GlassProfile.LEGACY_CANVAS
                )
            }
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
    val glass: GlassConfig
)

object ThemeEngine {
    fun resolve(
        preset: ThemePreset = ThemePreset.SHIBMA_LIQUID_GLASS,
        isDark: Boolean = true,
        @ColorInt customAccent: Int? = null,
        apiLevel: Int = Build.VERSION.SDK_INT,
        lowRamMode: Boolean = false
    ): ThemeTokens {
        val baseGlass = GlassConfig.forHardware(apiLevel, lowRamMode)
        return when (preset) {
            ThemePreset.SHIBMA_LIQUID_GLASS -> ThemeTokens(
                preset = preset,
                isDark = isDark,
                backgroundColor = if (isDark) 0xFF060912.toInt() else 0xFFEAF0FA.toInt(),
                surfaceColor = if (isDark) 0x4D121826 else 0xB8FFFFFF.toInt(),
                focusedSurfaceColor = if (isDark) 0x7A1C253B else 0xEAFFFFFF.toInt(),
                accentColor = customAccent ?: 0xFF38BDF8.toInt(),
                secondaryAccentColor = 0xFFA855F7.toInt(),
                primaryTextColor = if (isDark) 0xFFF8FAFC.toInt() else 0xFF0F172A.toInt(),
                secondaryTextColor = if (isDark) 0xFFCBD5E1.toInt() else 0xFF475569.toInt(),
                glass = baseGlass
            )

            ThemePreset.SHIBMA_MINIMAL -> ThemeTokens(
                preset = preset,
                isDark = isDark,
                backgroundColor = if (isDark) 0xFF0D1017.toInt() else 0xFFF5F7FB.toInt(),
                surfaceColor = if (isDark) 0xFF171C26.toInt() else 0xFFFFFFFF.toInt(),
                focusedSurfaceColor = if (isDark) 0xFF232B3A.toInt() else 0xFFE8EEF8.toInt(),
                accentColor = customAccent ?: 0xFF60A5FA.toInt(),
                secondaryAccentColor = 0xFF34D399.toInt(),
                primaryTextColor = if (isDark) 0xFFF1F5F9.toInt() else 0xFF0F172A.toInt(),
                secondaryTextColor = if (isDark) 0xFF94A3B8.toInt() else 0xFF475569.toInt(),
                glass = baseGlass.copy(
                    profile = GlassProfile.LEGACY_CANVAS,
                    chromaticDispersion = 0.25f,
                    reflectionIntensity = 0.2f
                )
            )

            ThemePreset.GOOGLE_TV -> ThemeTokens(
                preset = preset,
                isDark = true,
                backgroundColor = 0xFF0E131F.toInt(),
                surfaceColor = 0xFF1B2335.toInt(),
                focusedSurfaceColor = 0xFF283550.toInt(),
                accentColor = customAccent ?: 0xFF8AB4F8.toInt(),
                secondaryAccentColor = 0xFFC58AF9.toInt(),
                primaryTextColor = 0xFFF1F3F4.toInt(),
                secondaryTextColor = 0xFFBDC1C6.toInt(),
                glass = baseGlass.copy(chromaticDispersion = 0.4f)
            )

            ThemePreset.APPLE_TV -> ThemeTokens(
                preset = preset,
                isDark = isDark,
                backgroundColor = if (isDark) 0xFF09090C.toInt() else 0xFFF2F2F7.toInt(),
                surfaceColor = if (isDark) 0x551E1E24 else 0xCCF2F2F7.toInt(),
                focusedSurfaceColor = if (isDark) 0x802C2C36 else 0xFFFFFFFF.toInt(),
                accentColor = customAccent ?: 0xFF0A84FF.toInt(),
                secondaryAccentColor = 0xFF5E5CE6.toInt(),
                primaryTextColor = if (isDark) 0xFFFFFFFF.toInt() else 0xFF1C1C1E.toInt(),
                secondaryTextColor = if (isDark) 0xFFAEAEB2.toInt() else 0xFF636366.toInt(),
                glass = baseGlass
            )

            ThemePreset.CYBERPUNK -> ThemeTokens(
                preset = preset,
                isDark = true,
                backgroundColor = 0xFF080514.toInt(),
                surfaceColor = 0x66170E2E,
                focusedSurfaceColor = 0x99281754.toInt(),
                accentColor = customAccent ?: 0xFF00F5D4.toInt(),
                secondaryAccentColor = 0xFFFF2A85.toInt(),
                primaryTextColor = 0xFFFDF4FF.toInt(),
                secondaryTextColor = 0xFFD8B4FE.toInt(),
                glass = baseGlass.copy(chromaticDispersion = 1.45f, edgeBrightness = 1.0f)
            )

            ThemePreset.AMOLED_DARK -> ThemeTokens(
                preset = preset,
                isDark = true,
                backgroundColor = 0xFF000000.toInt(),
                surfaceColor = 0xFF0B0B0D.toInt(),
                focusedSurfaceColor = 0xFF17171C.toInt(),
                accentColor = customAccent ?: 0xFF38BDF8.toInt(),
                secondaryAccentColor = 0xFF818CF8.toInt(),
                primaryTextColor = 0xFFFFFFFF.toInt(),
                secondaryTextColor = 0xFFA1A1AA.toInt(),
                glass = baseGlass.copy(
                    profile = GlassProfile.LEGACY_CANVAS,
                    chromaticDispersion = 0.5f,
                    ambientGlow = 0.2f
                )
            )
        }
    }
}
