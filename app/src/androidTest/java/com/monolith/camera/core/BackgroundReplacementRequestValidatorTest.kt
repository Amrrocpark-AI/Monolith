
package com.monolith.camera.core

import java.nio.ByteBuffer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Tests combined validation of background replacement inputs.
 */
class BackgroundReplacementRequestValidatorTest {

    @Test
    fun acceptsValidReplacementRequest() {
        val result = validate()

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun rejectsMaskFromDifferentFrame() {
        val result = validate(
            maskTimestamp = 20L
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("Portrait mask:") &&
                    it.contains("timestamp does not match")
            }
        )
    }

    @Test
    fun rejectsInvalidCameraFrame() {
        val result = validate(
            frameWidth = 0
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.startsWith("Camera frame:")
            }
        )
    }

    @Test
    fun rejectsInvalidBackgroundImage() {
        val result = validate(
            backgroundBuffer = ByteBuffer.allocate(16)
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("Background image:") &&
                    it.contains("must be read-only")
            }
        )
    }

    @Test
    fun collectsErrorsFromAllInputs() {
        val result = validate(
            frameWidth = 0,
            maskTimestamp = 20L,
            backgroundBuffer = ByteBuffer.allocate(16)
        )

        assertFalse(result.isValid)

        assertTrue(
            result.errors.any {
                it.startsWith("Camera frame:")
            }
        )

        assertTrue(
            result.errors.any {
                it.startsWith("Portrait mask:")
            }
        )

        assertTrue(
            result.errors.any {
                it.startsWith("Background image:")
            }
        )
    }

    private fun validate(
        frameWidth: Int = 2,
        maskTimestamp: Long = 10L,
        backgroundBuffer: ByteBuffer = ByteBuffer.allocate(16)
            .asReadOnlyBuffer()
    ): BackgroundReplacementRequestValidationResult {

        return BackgroundReplacementRequestValidator.validate(
            frame = TestFrame(frameWidth),
            mask = TestMask(maskTimestamp),
            background = TestBackground(backgroundBuffer)
        )
    }

    private data class TestFrame(
        override val width: Int
    ) : CameraFrame {

        override val height = 2
        override val timestampNanos = 10L
        override val rotationDegrees = 0
        override val pixelFormat = CameraPixelFormat.RGBA_8888

        override val planes = listOf(
            CameraFramePlane(
                buffer = ByteBuffer.allocate(16)
                    .asReadOnlyBuffer(),
                rowStride = 8,
                pixelStride = 4
            )
        )

        override val cropRegion: CameraFrameCrop? = null

        override fun close() = Unit
    }

    private data class TestMask(
        override val frameTimestampNanos: Long
    ) : PortraitSegmentationMask {

        override val width = 2
        override val height = 2
        override val rowStride = 2

        override val alphaBuffer = ByteBuffer.allocate(4)
            .asReadOnlyBuffer()

        override fun close() = Unit
    }

    private data class TestBackground(
        override val rgbaBuffer: ByteBuffer
    ) : BackgroundReplacementImage {

        override val width = 2
        override val height = 2
        override val rowStride = 8
    }
}
