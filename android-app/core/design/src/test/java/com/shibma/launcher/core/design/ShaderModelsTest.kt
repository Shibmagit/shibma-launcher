package com.shibma.launcher.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShaderModelsTest {

    @Test
    fun shaderConfigRoundTripsViaJson() {
        val original = ShaderConfig(
            theme = ShaderTheme.AURORA_BOREALIS,
            quality = ShaderQuality.CRISP,
            colorHarmony = ShaderColorHarmony.CUSTOM_ACCENT,
            speed = 1.45f,
            intensity = 1.1f,
            fpsCapOverride = 60,
            interactiveFocusLight = false,
            pauseBehindDrawers = false
        )
        val restored = ShaderConfig.fromJsonObject(original.toJsonObject())
        assertEquals(original.theme, restored.theme)
        assertEquals(original.quality, restored.quality)
        assertEquals(original.colorHarmony, restored.colorHarmony)
        assertEquals(original.speed, restored.speed, 0.001f)
        assertEquals(original.intensity, restored.intensity, 0.001f)
        assertEquals(60, restored.fpsCapOverride)
        assertFalse(restored.interactiveFocusLight)
        assertFalse(restored.pauseBehindDrawers)
    }

    @Test
    fun themeConfigIncludesShaderAndTiltBackwardCompatibly() {
        val cfg = ThemeConfig(
            preset = ThemePreset.AURORA_GLASS,
            tilt3DEnabled = false,
            shader = ShaderConfig(theme = ShaderTheme.RAIN_GLASS, speed = 0.8f)
        )
        val parsed = ThemeConfig.fromJson(cfg.toJson())
        assertEquals(ThemePreset.AURORA_GLASS, parsed.preset)
        assertFalse(parsed.tilt3DEnabled)
        assertEquals(ShaderTheme.RAIN_GLASS, parsed.shader.theme)
        assertEquals(0.8f, parsed.shader.speed, 0.001f)

        val legacyParsed = ThemeConfig.fromJson("""{"preset":"APPLE_TV","isDark":true}""")
        assertEquals(ShaderTheme.OFF, legacyParsed.shader.theme)
        assertTrue(legacyParsed.tilt3DEnabled)
    }

    @Test
    fun qualityAndFpsCapResolveCleanly() {
        val auto = ShaderConfig(quality = ShaderQuality.AUTO, fpsCapOverride = 0)
        assertEquals(0.32f, auto.resolveRenderScale(0.32f), 0.001f)
        assertEquals(24, auto.resolveFpsCap(24))

        val eco = ShaderConfig(quality = ShaderQuality.ECO, fpsCapOverride = 0)
        assertEquals(0.32f, eco.resolveRenderScale(0.78f), 0.001f)
        assertEquals(20, eco.resolveFpsCap(60))

        val forced = ShaderConfig(quality = ShaderQuality.CRISP, fpsCapOverride = 30)
        assertEquals(0.78f, forced.resolveRenderScale(0.32f), 0.001f)
        assertEquals(30, forced.resolveFpsCap(60))
    }

    @Test
    fun allGlslShadersCompileCleanlyAgainstEs2Constraints() {
        ShaderTheme.entries.forEach { theme ->
            val src = ShaderLibraryGlsl.fragmentSourceFor(theme)
            assertTrue("Missing precision in $theme", src.contains("precision mediump float;"))
            assertTrue("Missing gl_FragColor in $theme", src.contains("gl_FragColor"))
            assertFalse("ES3 texture() forbidden in $theme", src.contains("texture("))
            assertFalse("ES3 round() forbidden in $theme", src.contains("round("))
            assertFalse("ES3 tanh() forbidden in $theme", src.contains("tanh("))
        }
    }
}
