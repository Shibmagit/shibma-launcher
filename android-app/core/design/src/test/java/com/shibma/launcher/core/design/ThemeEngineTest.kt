package com.shibma.launcher.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeEngineTest {

    @Test
    fun android7TargetUsesLegacyGlassProfile() {
        val tokens = ThemeEngine.resolve(
            preset = ThemePreset.SHIBMA_LIQUID_GLASS,
            isDark = true,
            apiLevel = 25,
            lowRamMode = true
        )
        assertEquals(GlassProfile.LEGACY_CANVAS, tokens.glass.profile)
        assertEquals(0f, tokens.glass.blurRadiusDp, 0.01f)
    }

    @Test
    fun modernBoxWithoutLowRamUnlocksAdvancedGlass() {
        val tokens = ThemeEngine.resolve(
            preset = ThemePreset.SHIBMA_LIQUID_GLASS,
            isDark = true,
            apiLevel = 33,
            lowRamMode = false
        )
        assertEquals(GlassProfile.ADVANCED_GPU, tokens.glass.profile)
        assertTrue(tokens.glass.chromaticDispersion >= 0.9f)
    }

    @Test
    fun themeConfigJsonRoundTripPreservesAllGlassSettings() {
        val original = ThemeConfig(
            preset = ThemePreset.CYBERPUNK,
            isDark = true,
            customAccentColor = 0xFF10B981.toInt(),
            iconShape = IconShapePreset.SQUIRCLE,
            fontChoice = FontChoice.MONOSPACE,
            wallpaperStyle = WallpaperStyle.AURORA_WAVE,
            backgroundDimAlpha = 0.45f,
            animationSpeed = 1.4f,
            focusBorderWidthDp = 3.0f,
            glass = GlassConfig(
                profileMode = GlassProfileMode.LEGACY_CANVAS,
                transparency = 0.24f,
                blurRadiusDp = 14f,
                refractionIntensity = 1.6f,
                chromaticDispersion = 1.75f,
                edgeBrightness = 1.25f,
                reflectionIntensity = 1.1f,
                fresnelIntensity = 1.3f,
                glassThickness = 1.4f,
                ambientGlow = 0.9f,
                highlightSpeed = 1.5f,
                cornerIllumination = 1.2f,
                adaptiveWallpaperTint = true
            )
        )
        val restored = ThemeConfig.fromJson(original.toJson())
        assertEquals(original.preset, restored.preset)
        assertEquals(original.customAccentColor, restored.customAccentColor)
        assertEquals(original.iconShape, restored.iconShape)
        assertEquals(original.fontChoice, restored.fontChoice)
        assertEquals(original.wallpaperStyle, restored.wallpaperStyle)
        assertEquals(original.glass.chromaticDispersion, restored.glass.chromaticDispersion, 0.001f)
        assertEquals(original.glass.cornerIllumination, restored.glass.cornerIllumination, 0.001f)
        assertEquals(original.reduceMotion, restored.reduceMotion)
        assertEquals(original.parallaxTilt, restored.parallaxTilt)
    }

    @Test
    fun lowRamKeepsLightweightFocusAnimationsUnlessReduceMotionIsEnabled() {
        val lowRamTokens = ThemeEngine.resolve(
            config = ThemeConfig(reduceMotion = false, parallaxTilt = true),
            apiLevel = 25,
            lowRamMode = true
        )
        assertTrue(lowRamTokens.animationSpeed > 0f)
        assertTrue(lowRamTokens.parallaxTilt)

        val reduced = ThemeEngine.resolve(
            config = ThemeConfig(reduceMotion = true, parallaxTilt = true),
            apiLevel = 34,
            lowRamMode = false
        )
        assertEquals(0f, reduced.animationSpeed, 0.001f)
        assertEquals(false, reduced.parallaxTilt)
    }

    @Test
    fun inbuiltNatureWallpapersAreMarkedAndRoundTrip() {
        val natureScenes = WallpaperStyle.entries.filter { it.isNatureScene }
        assertTrue(natureScenes.size >= 4)
        assertTrue(WallpaperStyle.ALPINE_TWILIGHT.isNatureScene)
        val cfg = ThemeConfig(wallpaperStyle = WallpaperStyle.AURORA_FOREST)
        val restored = ThemeConfig.fromJson(cfg.toJson())
        assertEquals(WallpaperStyle.AURORA_FOREST, restored.wallpaperStyle)
    }

    @Test
    fun stockNatureAndWildlifePhotosRoundTrip() {
        val nature = WallpaperStyle.entries.filter { it.isStockNaturePhoto }
        val wildlife = WallpaperStyle.entries.filter { it.isStockWildlifePhoto }
        assertEquals(4, nature.size)
        assertEquals(4, wildlife.size)
        assertEquals(8, WallpaperStyle.entries.count { it.isStockPhoto })
        val cfg = ThemeConfig(wallpaperStyle = WallpaperStyle.PHOTO_SNOW_LEOPARD)
        val restored = ThemeConfig.fromJson(cfg.toJson())
        assertEquals(WallpaperStyle.PHOTO_SNOW_LEOPARD, restored.wallpaperStyle)
    }

    @Test
    fun frostGlassOsPresetResolvesAndRoundTrips() {
        val cfg = ThemeConfig(preset = ThemePreset.FROST_GLASS_OS, isDark = true)
        val restored = ThemeConfig.fromJson(cfg.toJson())
        assertEquals(ThemePreset.FROST_GLASS_OS, restored.preset)
        val tokens = ThemeEngine.resolve(config = restored, apiLevel = 25, lowRamMode = true)
        assertEquals(ThemePreset.FROST_GLASS_OS, tokens.preset)
        assertEquals(0xFF2F8CFF.toInt(), tokens.accentColor)
        assertTrue(tokens.cornerRadiusDp >= 18f)
    }
}
