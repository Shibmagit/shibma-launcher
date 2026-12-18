package com.shibma.launcher.feature.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaroInputPacketTest {

    @Test
    fun parsesCaroBridgeJsonPacketCleanly() {
        val raw = """{"dx":12.5,"dy":-8.25,"scrollV":-2.0,"drag":true,"gesture":"home","click":true,"key":"DPAD_CENTER"}"""
        val pkt = CaroInputPacket.fromJson(raw)
        assertNotNull(pkt)
        assertEquals(12.5f, pkt!!.dx, 0.01f)
        assertEquals(-8.25f, pkt.dy, 0.01f)
        assertEquals(-2.0f, pkt.scrollVertical, 0.01f)
        assertEquals(true, pkt.dragActive)
        assertEquals("home", pkt.gesture)
        assertTrue(pkt.primaryClick)
        assertEquals("DPAD_CENTER", pkt.keyCodeName)
    }
}
