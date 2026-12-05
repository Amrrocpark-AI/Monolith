package com.monolith.camera.core

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Instrumentation tests for processed RGBA output validation.
 */
class RgbaFrameOutputValidatorTest {

    @Test
    fun acceptsBufferWithoutPaddingAfterLastRow() {
        val output = createOutput(
            width = 2,
            height = 2,
            rowStride = 12,
            buffer = ByteBuffer.allocate(20).asReadOnlyBuffer()
        )

        val result = RgbaFrameOutputValidator.validate(output)

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun rejectsBufferMissingRequiredPixelData() {
        val output = createOutput(
            width = 2,
            height = 2,
            rowStride = 12,
            buffer = ByteBuffer.allocate(19).asReadOnlyBuffer()
        )

        val result = RgbaFrameOutputValidator.validate(output)

        assertFalse(result.isValid)
        assertTrue(
            result.errors.contains(
                "Output buffer does not contain enough RGBA data."
            )
        )
    }

    @Test
    fun rejectsRowStrideSmallerThanRgbaRowSize() {
        val output = createOutput(
            width = 2,
            height = 1,
            rowStride = 7,
            buffer = ByteBuffer.allocate(8).asReadOnlyBuffer()
        )

        val result = RgbaFrameOutputValidator.validate(output)

        assertFalse(result.isValid)
        assertTrue(
            result.errors.contains(
                "Output row stride is smaller than the RGBA row size."
            )
        )
    }

    @Test
    fun rejectsWritableBuffer() {
        val output = createOutput(
            width = 1,
            height = 1,
            rowStride = 4,
            buffer = ByteBuffer.allocate(4)
        )

        val result = RgbaFrameOutputValidator.validate(output)

        assertFalse(result.isValid)
        assertTrue(
            result.errors.contains(
                "Output buffer must be read-only."
            )
        )
    }

    @Test
    fun rejectsNonPositiveDimensions() {
        val output = createOutput(
            width = 0,
            height = -1,
            rowStride = 4,
            buffer = ByteBuffer.allocate(4).asReadOnlyBuffer()
        )

        val result = RgbaFrameOutputValidator.validate(output)

        assertFalse(result.isValid)
        assertTrue(
            result.errors.contains("Output width must be positive.")
        )
        assertTrue(
            result.errors.contains("Output height must be positive.")
        )
    }

    @Test
    fun validationDoesNotChangeBufferPosition() {
        val buffer = ByteBuffer.allocate(22).asReadOnlyBuffer()
        buffer.position(2)

        val output = createOutput(
            width = 2,
            height = 2,
            rowStride = 12,
            buffer = buffer
        )

        val result = RgbaFrameOutputValidator.validate(output)

        assertTrue(result.isValid)
        assertEquals(2, buffer.position())
    }

    @Test
    fun bufferGetterReturnsIndependentViews() {
        val output = createOutput(
            width = 2,
            height = 2,
            rowStride = 8,
            buffer = ByteBuffer.allocate(16).asReadOnlyBuffer()
        )

        val firstView = output.rgbaBuffer
        val secondView = output.rgbaBuffer

        assertNotSame(firstView, secondView)
        assertTrue(firstView.isReadOnly)
        assertTrue(secondView.isReadOnly)

        firstView.position(4)

        assertEquals(0, secondView.position())
    }

    private fun createOutput(
        width: Int,
        height: Int,
        rowStride: Int,
        buffer: ByteBuffer
    ): RgbaFrameOutput {
        return object : RgbaFrameOutput {
            override val width = width
            override val height = height
            override val rowStride = rowStride
            override val alphaMode = RgbaAlphaMode.STRAIGHT

            override val rgbaBuffer: ByteBuffer
                get() = buffer.duplicate()

            override fun close() = Unit
        }
    }
}
