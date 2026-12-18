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
}
