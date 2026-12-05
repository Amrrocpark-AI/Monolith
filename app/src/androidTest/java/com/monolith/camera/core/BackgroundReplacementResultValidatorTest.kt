
package com.monolith.camera.core

import java.nio.ByteBuffer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Tests timestamp and memory integrity of replacement results.
 */
class BackgroundReplacementResultValidatorTest {

    @Test
    fun acceptsValidResult() {
        val result = validate()

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun rejectsMismatchedFrameTimestamp() {
        val result = validate(
            resultTimestamp = 20L
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("timestamp does not match")
            }
        )
    }

    @Test
    fun rejectsInvalidOutputDimensions() {
        val result = validate(
            outputWidth = 0
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("Replacement output:") &&
                    it.contains("width must be positive")
            }
        )
    }

    @Test
    fun rejectsWritableOutputBuffer() {
        val result = validate(
            outputBuffer = ByteBuffer.allocate(16)
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("Replacement output:") &&
                    it.contains("must be read-only")
            }
        )
    }

    @Test
    fun rejectsInsufficientOutputBuffer() {
        val result = validate(
            outputBuffer = ByteBuffer.allocate(8)
                .asReadOnlyBuffer()
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("Replacement output:") &&
                    it.contains("enough RGBA data")
            }
        )
    }

    private fun validate(
        resultTimestamp: Long = 10L,
        outputWidth: Int = 2,
        outputBuffer: ByteBuffer = ByteBuffer.allocate(16)
            .asReadOnlyBuffer()
    ): BackgroundReplacementResultValidationResult {

        val output = TestOutput(
            width = outputWidth,
            buffer = outputBuffer
        )

        val replacementResult = BackgroundReplacementResult(
            frameTimestampNanos = resultTimestamp,
            output = output
        )

        return BackgroundReplacementResultValidator.validate(
            result = replacementResult,
            expectedFrameTimestampNanos = 10L
        )
    }

    private class TestOutput(
        override val width: Int,
        private val buffer: ByteBuffer
    ) : BackgroundReplacementOutput {

        override val height = 2
        override val rowStride = 8
        override val alphaMode = RgbaAlphaMode.STRAIGHT

        override val rgbaBuffer: ByteBuffer
            get() = buffer.duplicate()

        override fun close() = Unit
    }
}
