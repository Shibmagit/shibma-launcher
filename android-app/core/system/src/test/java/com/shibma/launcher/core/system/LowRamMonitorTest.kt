package com.shibma.launcher.core.system

import com.shibma.launcher.core.design.ThemeConfig
import com.shibma.launcher.core.design.ThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LowRamMonitorTest {

    @Test
    fun detectsOneGbBoxAsLowRamHardware() {
        assertTrue(LowRamMonitor.isLowRamHardware(totalRamMb = 980L, systemLowRamFlag = false))
        assertTrue(LowRamMonitor.isLowRamHardware(totalRamMb = 2048L, systemLowRamFlag = true))
        assertFalse(LowRamMonitor.isLowRamHardware(totalRamMb = 2048L, systemLowRamFlag = false))
    }

    @Test
    fun parsesProcMeminfoLinesCleanly() {
        val sample = """
            MemTotal:        1012480 kB
            MemFree:          184320 kB
            MemAvailable:     412672 kB
        """.trimIndent()
        assertEquals(1012480L, LowRamMonitor.parseProcMemInfoKb(sample, "MemTotal"))
        assertEquals(412672L, LowRamMonitor.parseProcMemInfoKb(sample, "MemAvailable"))
    }

    @Test
    fun themeJsonEmbeddedInBackupParsesCorrectly() {
        val theme = ThemeConfig(preset = ThemePreset.APPLE_TV, iconShape = com.shibma.launcher.core.design.IconShapePreset.CIRCLE)
        val parsed = ThemeConfig.fromJson(theme.toJson())
        assertEquals(ThemePreset.APPLE_TV, parsed.preset)
        assertEquals(com.shibma.launcher.core.design.IconShapePreset.CIRCLE, parsed.iconShape)
    }
}
