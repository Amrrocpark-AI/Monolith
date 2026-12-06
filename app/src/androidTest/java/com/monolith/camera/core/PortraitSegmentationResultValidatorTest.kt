package com.monolith.camera.core

import java.nio.ByteBuffer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Tests validation of complete portrait segmentation results.
 */
class PortraitSegmentationResultValidatorTest {

    @Test
    fun acceptsValidSubjectFoundResult() {
        val result = validate(
            result = createResult(
                maskTimestamp = 10L
            )
        )

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun acceptsValidNoSubjectResult() {
        val result = validate(
            result = PortraitSegmentationResult(
                frameTimestampNanos = 10L,
                status = PortraitSegmentationStatus.NO_SUBJECT,
                mask = null,
                confidence = 0.1f
            )
        )

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun rejectsMismatchedResultTimestamp() {
        val result = validate(
            result = createResult(
                resultTimestamp = 20L,
                maskTimestamp = 20L
            )
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("result timestamp does not match")
            }
        )
    }

    @Test
    fun rejectsMaskFromDifferentFrame() {
        val result = validate(
            result = createResult(
                maskTimestamp = 20L
            )
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("Segmentation mask:") &&
                    it.contains("timestamp does not match")
            }
        )
    }

    @Test
    fun rejectsWritableMaskBuffer() {
        val result = validate(
            result = createResult(
                maskBuffer = ByteBuffer.allocate(4)
            )
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("must be read-only")
            }
        )
    }

    private fun validate(
        result: PortraitSegmentationResult
    ): PortraitSegmentationResultValidationResult {
        return PortraitSegmentationResultValidator.validate(
            result = result,
            expectedFrameTimestampNanos = 10L
        )
    }

    private fun createResult(
        resultTimestamp: Long = 10L,
        maskTimestamp: Long = 10L,
        maskBuffer: ByteBuffer = ByteBuffer.allocate(4)
            .asReadOnlyBuffer()
    ): PortraitSegmentationResult {
        return PortraitSegmentationResult(
            frameTimestampNanos = resultTimestamp,
            status = PortraitSegmentationStatus.SUBJECT_FOUND,
            mask = TestMask(
                frameTimestampNanos = maskTimestamp,
                alphaBuffer = maskBuffer
            ),
            confidence = 0.9f
        )
    }

    private data class TestMask(
        override val frameTimestampNanos: Long,
        override val alphaBuffer: ByteBuffer
    ) : PortraitSegmentationMask {

        override val width = 2
        override val height = 2
        override val rowStride = 2

        override fun close() = Unit
    }
}
