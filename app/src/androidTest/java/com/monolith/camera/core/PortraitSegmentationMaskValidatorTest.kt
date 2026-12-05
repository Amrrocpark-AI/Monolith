
package com.monolith.camera.core

import java.nio.ByteBuffer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Tests structural and timestamp integrity of segmentation masks.
 */
class PortraitSegmentationMaskValidatorTest {

    @Test
    fun acceptsValidMask() {
        val result = validate(createMask())

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun rejectsMismatchedFrameTimestamp() {
        val result = validate(
            createMask(timestamp = 20L),
            expectedTimestamp = 10L
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("timestamp does not match")
            }
        )
    }

    @Test
    fun rejectsNegativeMaskTimestamp() {
        val result = validate(
            createMask(timestamp = -1L)
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("timestamp cannot be negative")
            }
        )
    }

    @Test
    fun rejectsWritableBuffer() {
        val result = validate(
            createMask(
                buffer = ByteBuffer.allocate(4)
            )
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("must be read-only")
            }
        )
    }

    @Test
    fun rejectsInvalidDimensions() {
        val result = validate(
            createMask(width = 0)
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("width must be positive")
            }
        )
    }

    @Test
    fun rejectsRowStrideSmallerThanWidth() {
        val result = validate(
            createMask(rowStride = 1)
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("row stride is smaller")
            }
        )
    }

    @Test
    fun rejectsInsufficientRemainingBufferDespiteCapacity() {
        val buffer = ByteBuffer.allocate(8)
            .apply {
                position(5)
            }
            .asReadOnlyBuffer()

        val result = validate(
            createMask(buffer = buffer)
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("not contain enough alpha data")
            }
        )
    }

    private fun validate(
        mask: PortraitSegmentationMask,
        expectedTimestamp: Long = 10L
    ): PortraitSegmentationMaskValidationResult {
        return PortraitSegmentationMaskValidator.validate(
            mask = mask,
            expectedFrameTimestampNanos = expectedTimestamp
        )
    }

    private fun createMask(
        timestamp: Long = 10L,
        width: Int = 2,
        height: Int = 2,
        rowStride: Int = 2,
        buffer: ByteBuffer = ByteBuffer.allocate(4)
            .asReadOnlyBuffer()
    ): PortraitSegmentationMask {
        return TestMask(
            frameTimestampNanos = timestamp,
            width = width,
            height = height,
            rowStride = rowStride,
            alphaBuffer = buffer
        )
    }

    private data class TestMask(
        override val frameTimestampNanos: Long,
        override val width: Int,
        override val height: Int,
        override val rowStride: Int,
        override val alphaBuffer: ByteBuffer
    ) : PortraitSegmentationMask {

        override fun close() = Unit
    }
}
