package com.shibma.launcher.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidPillMotionTest {

    private fun advance(motion: LiquidPillMotion, seconds: Double, dt: Double = 1.0 / 60.0): Boolean {
        var active = true
        var elapsed = 0.0
        while (elapsed < seconds) {
            active = motion.tick(dt)
            elapsed += dt
            if (!active) break
        }
        return active
    }

    @Test
    fun snapToStartsCalmAndFlat() {
        val motion = LiquidPillMotion(2)
        assertTrue(motion.isFlat)
        assertEquals(2f, motion.index, 0.001f)
        assertEquals(0f, motion.liftX, 0.001f)
        assertEquals(0f, motion.liftY, 0.001f)
        assertEquals(0f, motion.glassPresence, 0.001f)
        assertEquals(0f, motion.squashDeviation, 0.001f)
    }

    @Test
    fun moveToLiftsLensPillAndOvershootsSubtly() {
        val motion = LiquidPillMotion(0)
        motion.moveTo(3)
        assertFalse(motion.isFlat)

        var maxLiftX = 0f
        var maxLiftY = 0f
        var maxGlass = 0f
        var maxAbsSquash = 0f

        for (i in 0 until 45) {
            motion.tick(1.0 / 60.0)
            if (motion.liftX > maxLiftX) maxLiftX = motion.liftX
            if (motion.liftY > maxLiftY) maxLiftY = motion.liftY
            if (motion.glassPresence > maxGlass) maxGlass = motion.glassPresence
            val sq = kotlin.math.abs(motion.squashDeviation)
            if (sq > maxAbsSquash) maxAbsSquash = sq
        }

        assertTrue("Expected horizontal lift overshoot > 0.9f, got $maxLiftX", maxLiftX > 0.9f)
        assertTrue("Expected vertical lift overshoot > 0.9f, got $maxLiftY", maxLiftY > 0.9f)
        assertTrue("Expected lens glass presence > 0.8f, got $maxGlass", maxGlass > 0.8f)
        assertTrue("Expected visible squash/stretch deviation, got $maxAbsSquash", maxAbsSquash > 0.005f)
    }

    @Test
    fun moveToSettlesFlatAndZeroedAtTarget() {
        val motion = LiquidPillMotion(0)
        motion.moveTo(4)
        val stillRunning = advance(motion, seconds = 2.5)
        assertFalse("Expected motion to finish cleanly within 2.5s", stillRunning)
        assertTrue(motion.isFlat)
        assertEquals(4f, motion.index, 0.004f)
        assertEquals(0f, motion.glassPresence, 0.01f)
        assertEquals(0f, motion.liftX, 0.01f)
        assertEquals(0f, motion.liftY, 0.01f)
        assertEquals(0f, motion.squashDeviation, 0.01f)
    }

    @Test
    fun rapidRetargetingRemainsFiniteAndConverges() {
        val motion = LiquidPillMotion(0)
        motion.moveTo(5)
        advance(motion, seconds = 0.08)
        motion.moveTo(1)
        advance(motion, seconds = 0.06)
        motion.moveTo(2)
        val stillRunning = advance(motion, seconds = 3.0)
        assertFalse(stillRunning)
        assertTrue(motion.isFlat)
        assertEquals(2f, motion.index, 0.004f)
        assertFalse(motion.index.isNaN())
        assertFalse(motion.liftY.isNaN())
    }

    @Test
    fun longFrameSpikeIsClampedSafely() {
        val motion = LiquidPillMotion(0)
        motion.moveTo(3)
        repeat(10) {
            motion.tick(0.25)
            assertFalse(motion.index.isNaN())
            assertFalse(motion.liftX.isNaN())
            assertFalse(motion.liftY.isNaN())
            assertFalse(motion.squashDeviation.isNaN())
            assertTrue(motion.glassPresence in 0f..1f)
        }
        val settled = !advance(motion, seconds = 3.0)
        assertTrue(settled)
        assertEquals(3f, motion.index, 0.004f)
    }
}
