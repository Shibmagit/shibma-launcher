package com.shibma.launcher.core.design

import kotlin.math.abs
import kotlin.math.exp

/**
 * Pure-Kotlin 3-spring lifted optical lens pill motion engine for segmented navigation bars:
 * - Travel spring glides smoothly between tab indices
 * - Dual under-damped axis lift springs inflate the pill upward past the capsule bar mid-flight
 * - Material spring settles width/height squash-and-stretch driven by travel acceleration
 * - Smooth exponential handoff transitions the magnifying optical lens into a calm flat resting pill
 *
 * Uses fixed 1/240 s semi-implicit Euler substeps so long/dropped frames stay unconditionally stable.
 */
class LiquidPillMotion(initialIndex: Int = 0) {

    var index: Float = initialIndex.toFloat()
        private set
    var liftX: Float = 0f
        private set
    var liftY: Float = 0f
        private set
    var squashDeviation: Float = 0f
        private set
    var glassPresence: Float = 0f
        private set
    var isFlat: Boolean = true
        private set

    var targetIndex: Int = initialIndex
        private set

    private var startIndex: Double = initialIndex.toDouble()
    private var idxPos: Double = initialIndex.toDouble()
    private var idxVel: Double = 0.0

    private var liftXPos: Double = 0.0
    private var liftXVel: Double = 0.0
    private var liftYPos: Double = 0.0
    private var liftYVel: Double = 0.0
    private var liftTarget: Double = 0.0

    private var matPos: Double = 0.0
    private var matVel: Double = 0.0
    private var glassVal: Double = 0.0
    private var prevIdxVel: Double = 0.0
    private var accelSmoothed: Double = 0.0

    fun snapTo(tabIndex: Int) {
        targetIndex = tabIndex
        startIndex = tabIndex.toDouble()
        idxPos = tabIndex.toDouble()
        idxVel = 0.0
        prevIdxVel = 0.0
        accelSmoothed = 0.0
        liftXPos = 0.0
        liftXVel = 0.0
        liftYPos = 0.0
        liftYVel = 0.0
        liftTarget = 0.0
        matPos = 0.0
        matVel = 0.0
        glassVal = 0.0
        syncOutputs()
        isFlat = true
    }

    fun moveTo(tabIndex: Int, instant: Boolean = false) {
        if (instant) {
            snapTo(tabIndex)
            return
        }
        if (targetIndex == tabIndex && !isFlat) return
        startIndex = idxPos
        targetIndex = tabIndex
        liftTarget = 1.0
        if (glassVal < 0.35) glassVal = 0.35
        isFlat = false
    }

    /**
     * Advances the physics simulation by [dtSeconds].
     * Returns `true` while motion is still active, or `false` once completely settled and flat.
     */
    fun tick(dtSeconds: Double): Boolean {
        if (isFlat) return false
        val clampedDt = dtSeconds.coerceIn(0.0, MAX_FRAME_DT)
        if (clampedDt <= 0.0) return true

        var remaining = clampedDt
        while (remaining > 1e-6) {
            val h = if (remaining > FIXED_DT) FIXED_DT else remaining
            stepSub(h)
            remaining -= h
        }

        val travelDist = abs(targetIndex.toDouble() - idxPos)
        val settled = travelDist < POS_EPSILON &&
            abs(idxVel) < VEL_EPSILON &&
            liftTarget == 0.0 &&
            abs(liftXPos) < LIFT_EPSILON &&
            abs(liftYPos) < LIFT_EPSILON &&
            abs(liftXVel) < VEL_EPSILON &&
            abs(liftYVel) < VEL_EPSILON &&
            abs(matPos) < LIFT_EPSILON &&
            glassVal < 0.01

        if (settled) {
            snapTo(targetIndex)
            return false
        }

        syncOutputs()
        isFlat = false
        return true
    }

    private fun stepSub(h: Double) {
        val target = targetIndex.toDouble()
        val idxAcc = TRAVEL_STIFFNESS * (target - idxPos) - TRAVEL_DAMPING * idxVel
        idxVel += idxAcc * h
        idxPos += idxVel * h

        val totalSpan = abs(target - startIndex)
        val progress = if (totalSpan > 1e-4) {
            (1.0 - abs(target - idxPos) / totalSpan).coerceIn(0.0, 1.0)
        } else {
            1.0
        }

        if (progress >= HANDOVER_START && abs(idxVel) < 2.2) {
            liftTarget = 0.0
        }

        val lxAcc = LIFT_STIFFNESS * (liftTarget - liftXPos) - LIFT_DAMPING_X * liftXVel
        liftXVel += lxAcc * h
        liftXPos += liftXVel * h

        val lyAcc = LIFT_STIFFNESS * (liftTarget - liftYPos) - LIFT_DAMPING_Y * liftYVel
        liftYVel += lyAcc * h
        liftYPos += liftYVel * h

        val rawAccel = (idxVel - prevIdxVel) / h
        prevIdxVel = idxVel
        accelSmoothed += (rawAccel - accelSmoothed) * (1.0 - exp(-h / 0.03))
        val targetSquash = (accelSmoothed * SQUASH_GAIN).coerceIn(-0.14, 0.14)

        val matAcc = MATERIAL_STIFFNESS * (targetSquash - matPos) - MATERIAL_DAMPING * matVel
        matVel += matAcc * h
        matPos += matVel * h

        val tau = if (liftTarget > 0.5) GLASS_RETURN_TAU else HANDOVER_TAU
        val glassTarget = if (liftTarget > 0.5) 1.0 else 0.0
        glassVal += (glassTarget - glassVal) * (1.0 - exp(-h / tau))
    }

    private fun syncOutputs() {
        index = idxPos.toFloat()
        liftX = liftXPos.toFloat().coerceIn(-0.18f, 1.25f)
        liftY = liftYPos.toFloat().coerceIn(-0.18f, 1.25f)
        squashDeviation = matPos.toFloat().coerceIn(-0.14f, 0.14f)
        glassPresence = glassVal.toFloat().coerceIn(0f, 1f)
    }

    companion object {
        const val PILL_GROW_HEIGHT_DP = 9f
        const val PILL_GROW_WIDTH_DP = 10f

        const val TRAVEL_STIFFNESS = 280.0
        const val TRAVEL_DAMPING = 31.4

        const val LIFT_STIFFNESS = 250.0
        const val LIFT_DAMPING_X = 19.0
        const val LIFT_DAMPING_Y = 22.1

        const val MATERIAL_STIFFNESS = 1000.0
        const val MATERIAL_DAMPING = 63.3

        const val HANDOVER_START = 0.92
        const val HANDOVER_TAU = 0.09
        const val GLASS_RETURN_TAU = 0.05

        private const val FIXED_DT = 1.0 / 240.0
        private const val MAX_FRAME_DT = 0.05
        private const val SQUASH_GAIN = 0.0045
        private const val POS_EPSILON = 0.003
        private const val VEL_EPSILON = 0.02
        private const val LIFT_EPSILON = 0.008
    }
}
