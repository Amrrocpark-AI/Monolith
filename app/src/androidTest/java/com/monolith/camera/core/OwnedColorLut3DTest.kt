
package com.monolith.camera.core

import java.nio.FloatBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Ownership and immutability tests for OwnedColorLut3D.
 */
class OwnedColorLut3DTest {

    @Test
    fun copiesSourceDataDuringCreation() {
        val source = FloatBuffer.wrap(FloatArray(24) { 0.5f })

        val lut = OwnedColorLut3D.create(
            edgeSize = 2,
            source = source
        )

        source.put(0, 0.9f)

        assertEquals(0.5f, lut.values.get(0), 0f)
    }

    @Test
    fun returnsReadOnlyBuffer() {
        val lut = createValidLut()

        assertTrue(lut.values.isReadOnly)
    }

    @Test
    fun returnsIndependentBufferViews() {
        val lut = createValidLut()

        val first = lut.values
        val second = lut.values

        assertNotSame(first, second)

        first.position(3)

        assertEquals(0, second.position())
    }

    @Test
    fun returnedBufferCannotBeModified() {
        val lut = createValidLut()
        val buffer = lut.values

        assertTrue(buffer.isReadOnly)

        var rejected = false

        try {
            buffer.put(0, 0.9f)
        } catch (_: java.nio.ReadOnlyBufferException) {
            rejected = true
        }

        assertTrue(rejected)
        assertEquals(0.5f, lut.values.get(0), 0f)
    }

    @Test
    fun createdLutPassesStructuralValidation() {
        val result = ColorLut3DValidator.validate(createValidLut())

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun rejectsIncorrectSourceSize() {
        var rejected = false

        try {
            OwnedColorLut3D.create(
                edgeSize = 2,
                source = FloatBuffer.wrap(FloatArray(23) { 0.5f })
            )
        } catch (_: IllegalArgumentException) {
            rejected = true
        }

        assertTrue(rejected)
    }

    private fun createValidLut(): OwnedColorLut3D {
        return OwnedColorLut3D.create(
            edgeSize = 2,
            source = FloatBuffer.wrap(FloatArray(24) { 0.5f })
        )
    }
}
