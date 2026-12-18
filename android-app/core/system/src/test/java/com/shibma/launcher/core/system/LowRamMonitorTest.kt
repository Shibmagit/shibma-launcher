package com.shibma.launcher.core.system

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
}
