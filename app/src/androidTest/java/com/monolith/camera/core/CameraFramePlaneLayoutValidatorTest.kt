
package com.monolith.camera.core

import java.nio.ByteBuffer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Tests camera frame plane layout validation.
 */
class CameraFramePlaneLayoutValidatorTest {

    @Test
    fun acceptsValidRgbaFrame() {
        val result = validate(
            width = 2,
            height = 2,
            format = CameraPixelFormat.RGBA_8888,
            planes = listOf(plane(16, 8, 4))
        )

        assertTrue(result.isValid)
    }

    @Test
    fun rejectsInsufficientRgbaBuffer() {
        val result = validate(
            width = 2,
            height = 2,
            format = CameraPixelFormat.RGBA_8888,
            planes = listOf(plane(19, 12, 4))
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsIncorrectRgbaPlaneCount() {
        val result = validate(
            width = 2,
            height = 2,
            format = CameraPixelFormat.RGBA_8888,
            planes = emptyList()
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsRowStrideSmallerThanRequired() {
        val result = validate(
            width = 2,
            height = 2,
            format = CameraPixelFormat.RGBA_8888,
            planes = listOf(plane(16, 7, 4))
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsZeroFrameWidth() {
        val result = validate(
            width = 0,
            height = 2,
            format = CameraPixelFormat.RGBA_8888,
            planes = listOf(plane(16, 8, 4))
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsNegativeFrameHeight() {
        val result = validate(
            width = 2,
            height = -1,
            format = CameraPixelFormat.RGBA_8888,
            planes = listOf(plane(16, 8, 4))
        )

        assertFalse(result.isValid)
    }

    @Test
    fun acceptsOddSizedYuvFrame() {
        val result = validate(
            width = 3,
            height = 3,
            format = CameraPixelFormat.YUV_420_888,
            planes = listOf(
                plane(9, 3, 1),
                plane(4, 2, 1),
                plane(4, 2, 1)
            )
        )

        assertTrue(result.isValid)
    }

    @Test
    fun rejectsYuvFrameWithMissingPlane() {
        val result = validate(
            width = 3,
            height = 3,
            format = CameraPixelFormat.YUV_420_888,
            planes = listOf(
                plane(9, 3, 1),
                plane(4, 2, 1)
            )
        )

        assertFalse(result.isValid)
    }

    @Test
    fun acceptsYuvFrameWithChromaPixelStrideTwo() {
        val result = validate(
            width = 4,
            height = 4,
            format = CameraPixelFormat.YUV_420_888,
            planes = listOf(
                plane(16, 4, 1),
                plane(8, 4, 2),
                plane(8, 4, 2)
            )
        )

        assertTrue(result.isValid)
    }

    @Test
    fun acceptsOddSizedYuvFrameWithChromaPixelStrideTwo() {
        val result = validate(
            width = 3,
            height = 3,
            format = CameraPixelFormat.YUV_420_888,
            planes = listOf(
                plane(9, 3, 1),
                plane(8, 4, 2),
                plane(8, 4, 2)
            )
        )

        assertTrue(result.isValid)
    }

    @Test
    fun rejectsYuvFrameWhenYPlanePixelStrideIsNotOne() {
        val result = validate(
            width = 4,
            height = 4,
            format = CameraPixelFormat.YUV_420_888,
            planes = listOf(
                plane(32, 8, 2),
                plane(8, 4, 2),
                plane(8, 4, 2)
            )
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsYuvFrameWhenChromaRowStridesDoNotMatch() {
        val result = validate(
            width = 4,
            height = 4,
            format = CameraPixelFormat.YUV_420_888,
            planes = listOf(
                plane(16, 4, 1),
                plane(8, 4, 2),
                plane(12, 6, 2)
            )
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsYuvFrameWhenChromaPixelStridesDoNotMatch() {
        val result = validate(
            width = 4,
            height = 4,
            format = CameraPixelFormat.YUV_420_888,
            planes = listOf(
                plane(16, 4, 1),
                plane(8, 4, 2),
                plane(8, 4, 1)
            )
        )

        assertFalse(result.isValid)
    }
    @Test
    fun rejectsYuvFrameWithInsufficientChromaRowStride() {
        val result = validate(
            width = 4,
            height = 4,
            format = CameraPixelFormat.YUV_420_888,
            planes = listOf(
                plane(16, 4, 1),
                plane(8, 2, 2),
                plane(8, 4, 2)
            )
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsYuvFrameWithInsufficientChromaBuffer() {
        val result = validate(
            width = 4,
            height = 4,
            format = CameraPixelFormat.YUV_420_888,
            planes = listOf(
                plane(16, 4, 1),
                plane(6, 4, 2),
                plane(8, 4, 2)
            )
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsUnknownPixelFormat() {
        val result = validate(
            width = 2,
            height = 2,
            format = CameraPixelFormat.UNKNOWN,
            planes = listOf(plane(16, 8, 4))
        )

        assertFalse(result.isValid)
    }

    @Test
    fun acceptsBufferWithNonZeroPositionWhenRemainingIsSufficient() {
        val buffer = ByteBuffer.allocate(20)
        buffer.position(4)

        val result = validate(
            width = 2,
            height = 2,
            format = CameraPixelFormat.RGBA_8888,
            planes = listOf(
                CameraFramePlane(
                    buffer = buffer.asReadOnlyBuffer(),
                    rowStride = 8,
                    pixelStride = 4
                )
            )
        )

        assertTrue(result.isValid)
    }

    @Test
    fun rejectsBufferWhenRemainingIsInsufficientDespiteCapacity() {
        val buffer = ByteBuffer.allocate(20)
        buffer.position(5)

        val result = validate(
            width = 2,
            height = 2,
            format = CameraPixelFormat.RGBA_8888,
            planes = listOf(
                CameraFramePlane(
                    buffer = buffer.asReadOnlyBuffer(),
                    rowStride = 8,
                    pixelStride = 4
                )
            )
        )

        assertFalse(result.isValid)
    }

    @Test
    fun acceptsValidRgb888FrameWithRowPadding() {
        val result = validate(
            width = 2,
            height = 2,
            format = CameraPixelFormat.RGB_888,
            planes = listOf(plane(16, 8, 3))
        )

        assertTrue(result.isValid)
    }

    @Test
    fun rejectsRgb888FrameWithInsufficientPixelStride() {
        val result = validate(
            width = 2,
            height = 2,
            format = CameraPixelFormat.RGB_888,
            planes = listOf(plane(16, 8, 2))
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsRgb888FrameWithInsufficientRowStride() {
        val result = validate(
            width = 2,
            height = 2,
            format = CameraPixelFormat.RGB_888,
            planes = listOf(plane(16, 5, 3))
        )

        assertFalse(result.isValid)
    }

    @Test
    fun rejectsRgb888FrameWithInsufficientBuffer() {
        val result = validate(
            width = 2,
            height = 2,
            format = CameraPixelFormat.RGB_888,
            planes = listOf(plane(13, 8, 3))
        )

        assertFalse(result.isValid)
    }

    private fun validate(
        width: Int,
        height: Int,
        format: CameraPixelFormat,
        planes: List<CameraFramePlane>
    ): CameraFramePlaneLayoutValidationResult {

        return CameraFramePlaneLayoutValidator.validate(
            TestFrame(
                width = width,
                height = height,
                pixelFormat = format,
                planes = planes
            )
        )
    }

    private fun plane(
        capacity: Int,
        rowStride: Int,
        pixelStride: Int
    ): CameraFramePlane {
        return CameraFramePlane(
            buffer = ByteBuffer.allocate(capacity)
                .asReadOnlyBuffer(),
            rowStride = rowStride,
            pixelStride = pixelStride
        )
    }

    private data class TestFrame(
        override val width: Int,
        override val height: Int,
        override val pixelFormat: CameraPixelFormat,
        override val planes: List<CameraFramePlane>
    ) : CameraFrame {

        override val timestampNanos = 1L
        override val rotationDegrees = 0
        override val cropRegion: CameraFrameCrop? = null

        override fun close() = Unit
    }
}
