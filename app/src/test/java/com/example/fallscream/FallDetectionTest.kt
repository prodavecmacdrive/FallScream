package com.example.fallscream

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.sqrt

class FallDetectionTest {

    @Test
    fun testGForceCalculation() {
        val x = 0f
        val y = 0f
        val z = 9.80665f
        val gravityEarth = 9.80665f

        val gForce = sqrt(x * x + y * y + z * z) / gravityEarth
        assertEquals(1.0f, gForce, 0.01f)

        val x2 = 0f
        val y2 = 0f
        val z2 = 0f
        val gForce2 = sqrt(x2 * x2 + y2 * y2 + z2 * z2) / gravityEarth
        assertEquals(0.0f, gForce2, 0.01f)
    }
}
