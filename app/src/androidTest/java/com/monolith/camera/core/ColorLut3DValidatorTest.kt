
package com.monolith.camera.core

import java.nio.FloatBuffer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Adversarial tests for 3D LUT structural validation.
 */
class ColorLut3DValidatorTest {

    @Test
    fun acceptsValidReadOnlyLut() {
        val result = ColorLut3DValidator.validate(
            createLut(FloatArray(24) { 0.5f }.asList())
        )

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun rejectsEdgeSizeBelowMinimum() {
        val result = ColorLut3DValidator.validate(
            createLut(emptyList(), edgeSize = 1)
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsEdgeSizeAboveMaximum() {
        val result = ColorLut3DValidator.validate(
            createLut(emptyList(), edgeSize = 66)
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsIncorrectComponentCount() {
        val result = ColorLut3DValidator.validate(
            createLut(FloatArray(23) { 0.5f }.asList())
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsWritableBuffer() {
        val result = ColorLut3DValidator.validate(
            createLut(
                FloatArray(24) { 0.5f }.asList(),
                readOnly = false
            )
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsNaNComponent() {
        val values = MutableList(24) { 0.5f }
        values[5] = Float.NaN

        val result = ColorLut3DValidator.validate(createLut(values))

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsInfiniteComponent() {
        val values = MutableList(24) { 0.5f }
        values[7] = Float.POSITIVE_INFINITY

        val result = ColorLut3DValidator.validate(createLut(values))

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsComponentOutsideNormalizedRange() {
        val values = MutableList(24) { 0.5f }
        values[9] = 1.1f

        val result = ColorLut3DValidator.validate(createLut(values))

        assertFalse(result.isValid)
    }

    private fun createLut(
        components: List<Float>,
        edgeSize: Int = 2,
        readOnly: Boolean = true
    ): ColorLut3D {
        val source = FloatBuffer.wrap(components.toFloatArray())
        val buffer = if (readOnly) {
            source.asReadOnlyBuffer()
        } else {
            source
        }

        return object : ColorLut3D {
            override val edgeSize: Int = edgeSize
            override val values: FloatBuffer = buffer
        }
    }
}
