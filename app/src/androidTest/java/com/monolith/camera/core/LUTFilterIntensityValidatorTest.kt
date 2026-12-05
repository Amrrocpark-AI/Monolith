
package com.monolith.camera.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Boundary and invalid-value tests for LUT intensity.
 */
class LUTFilterIntensityValidatorTest {

    @Test
    fun acceptsMinimumIntensity() {
        val result = LUTFilterIntensityValidator.validate(0f)

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun acceptsMaximumIntensity() {
        val result = LUTFilterIntensityValidator.validate(1f)

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun acceptsIntermediateIntensity() {
        val result = LUTFilterIntensityValidator.validate(0.5f)

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun rejectsNegativeIntensity() {
        val result = LUTFilterIntensityValidator.validate(-0.01f)

        assertFalse(result.isValid)
        assertEquals(1, result.errors.size)
    }

    @Test
    fun rejectsIntensityAboveMaximum() {
        val result = LUTFilterIntensityValidator.validate(1.01f)

        assertFalse(result.isValid)
        assertEquals(1, result.errors.size)
    }

    @Test
    fun rejectsNaN() {
        val result = LUTFilterIntensityValidator.validate(Float.NaN)

        assertFalse(result.isValid)
        assertEquals(1, result.errors.size)
    }

    @Test
    fun rejectsPositiveInfinity() {
        val result =
            LUTFilterIntensityValidator.validate(Float.POSITIVE_INFINITY)

        assertFalse(result.isValid)
        assertEquals(1, result.errors.size)
    }

    @Test
    fun rejectsNegativeInfinity() {
        val result =
            LUTFilterIntensityValidator.validate(Float.NEGATIVE_INFINITY)

        assertFalse(result.isValid)
        assertEquals(1, result.errors.size)
    }
}
