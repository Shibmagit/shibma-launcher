package com.shibma.launcher.core.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalTvCoreTest {

    @Test
    fun detectsThreeHardwareTiersAccurately() {
        assertEquals(HardwareTier.LITE, LowRamMonitor.detectTier(1024L, systemLowRamFlag = false))
        assertEquals(HardwareTier.LITE, LowRamMonitor.detectTier(4096L, systemLowRamFlag = true))
        assertEquals(HardwareTier.BALANCED, LowRamMonitor.detectTier(2048L, systemLowRamFlag = false))
        assertEquals(HardwareTier.FLAGSHIP, LowRamMonitor.detectTier(3072L, systemLowRamFlag = false))

        assertEquals(4, LowRamMonitor.policyForTier(HardwareTier.LITE).gridColumns)
        assertEquals(5, LowRamMonitor.policyForTier(HardwareTier.BALANCED).gridColumns)
        assertEquals(6, LowRamMonitor.policyForTier(HardwareTier.FLAGSHIP).gridColumns)
        assertFalse(LowRamMonitor.policyForTier(HardwareTier.LITE).allow3DTilt)
        assertTrue(LowRamMonitor.policyForTier(HardwareTier.FLAGSHIP).allow3DTilt)
    }

    @Test
    fun dayNightScheduleHandlesOvernightWindow() {
        assertTrue(DayNightSchedule.isNightHour(22, dayStartHour = 7, nightStartHour = 19))
        assertTrue(DayNightSchedule.isNightHour(3, dayStartHour = 7, nightStartHour = 19))
        assertFalse(DayNightSchedule.isNightHour(12, dayStartHour = 7, nightStartHour = 19))
        assertFalse(DayNightSchedule.isNightHour(7, dayStartHour = 7, nightStartHour = 19))
        assertTrue(DayNightSchedule.isNightHour(19, dayStartHour = 7, nightStartHour = 19))
    }

    @Test
    fun profilesSerializeAndFallbackSafely() {
        val list = listOf(
            LauncherProfile("family", "Family", isKidsMode = false),
            LauncherProfile("cinema", "Cinema", isKidsMode = false, accentOverride = 0xFFF59E0B.toInt())
        )
        val raw = LauncherProfile.serializeList(list)
        val parsed = LauncherProfile.parseList(raw)
        assertEquals(2, parsed.size)
        assertEquals("Cinema", parsed[1].name)
        assertEquals(0xFFF59E0B.toInt(), parsed[1].accentOverride)

        val fallback = LauncherProfile.parseList("not-json")
        assertEquals(LauncherProfile.DEFAULTS.size, fallback.size)
    }
}
