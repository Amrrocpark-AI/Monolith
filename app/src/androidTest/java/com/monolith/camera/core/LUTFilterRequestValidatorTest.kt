
package com.monolith.camera.core

import java.nio.ByteBuffer
import java.nio.FloatBuffer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Tests combined validation of LUT filtering requests.
 */
class LUTFilterRequestValidatorTest {

    @Test
    fun acceptsValidRequest() {
        val result = LUTFilterRequestValidator.validate(
            frame = createValidFrame(),
            lut = createValidLut(),
            intensity = 0.5f
        )

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun rejectsInvalidFrame() {
        val result = LUTFilterRequestValidator.validate(
            frame = createValidFrame(width = 0),
            lut = createValidLut(),
            intensity = 0.5f
        )

        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.startsWith("Frame:") })
    }

    @Test
    fun rejectsFrameWithInsufficientPlaneBuffer() {
        val result = LUTFilterRequestValidator.validate(
            frame = createValidFrame(height = 3),
            lut = createValidLut(),
            intensity = 0.5f
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.startsWith("Frame layout:")
            }
        )
    }

    @Test
    fun rejectsInvalidLut() {
        val invalidLut = OwnedColorLut3D.create(
            edgeSize = 2,
            source = FloatBuffer.wrap(
                FloatArray(24) { 0.5f }
            )
        )

        val result = LUTFilterRequestValidator.validate(
            frame = createValidFrame(),
            lut = InvalidLut(invalidLut),
            intensity = 0.5f
        )

        assertFalse(result.isValid)
        assertTrue(result.errors.any { it.startsWith("LUT:") })
    }

    @Test
    fun rejectsInvalidIntensity() {
        val result = LUTFilterRequestValidator.validate(
            frame = createValidFrame(),
            lut = createValidLut(),
            intensity = Float.NaN
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.startsWith("Intensity:")
            }
        )
    }


    @Test
    fun collectsErrorsFromAllRequestParts() {
        val result = LUTFilterRequestValidator.validate(
            frame = createValidFrame(width = 0),
            lut = InvalidLut(createValidLut()),
            intensity = Float.POSITIVE_INFINITY
        )

        assertFalse(result.isValid)

        assertTrue(
            result.errors.any {
                it.startsWith("Frame:")
            }
        )

        assertTrue(
            result.errors.any {
                it.startsWith("Frame layout:")
            }
        )

        assertTrue(
            result.errors.any {
                it.startsWith("LUT:")
            }
        )

        assertTrue(
            result.errors.any {
                it.startsWith("Intensity:")
            }
        )
    }

    @Test
    fun acceptsRequestWithNonZeroBufferPositionWhenRemainingIsSufficient() {
        val result = LUTFilterRequestValidator.validate(
            frame = createFrameWithBufferPosition(4),
            lut = createValidLut(),
            intensity = 0.5f
        )

        assertTrue(result.isValid)
    }

    @Test
    fun rejectsRequestWithInsufficientRemainingBufferDespiteCapacity() {
        val result = LUTFilterRequestValidator.validate(
            frame = createFrameWithBufferPosition(5),
            lut = createValidLut(),
            intensity = 0.5f
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.startsWith("Frame layout:")
            }
        )
    }

    private fun createFrameWithBufferPosition(
        position: Int
    ): CameraFrame {
        val buffer = ByteBuffer.allocate(20)
        buffer.position(position)

        return TestCameraFrame(
            width = 2,
            height = 2,
            timestampNanos = 1L,
            rotationDegrees = 0,
            pixelFormat = CameraPixelFormat.RGBA_8888,
            planes = listOf(
                CameraFramePlane(
                    buffer = buffer.asReadOnlyBuffer(),
                    rowStride = 8,
                    pixelStride = 4
                )
            ),
            cropRegion = null
        )
    }

    private fun createValidFrame(
        width: Int = 2,
        height: Int = 2
    ): CameraFrame {
        return TestCameraFrame(
            width = width,
            height = height,
            timestampNanos = 1L,
            rotationDegrees = 0,
            pixelFormat = CameraPixelFormat.RGBA_8888,
            planes = listOf(
                CameraFramePlane(
                    buffer = ByteBuffer.allocate(16)
                        .asReadOnlyBuffer(),
                    rowStride = 8,
                    pixelStride = 4
                )
            ),
            cropRegion = null
        )
    }

    private fun createValidLut(): OwnedColorLut3D {
        return OwnedColorLut3D.create(
            edgeSize = 2,
            source = FloatBuffer.wrap(
                FloatArray(24) { 0.5f }
            )
        )
    }

    private data class TestCameraFrame(
        override val width: Int,
        override val height: Int,
        override val timestampNanos: Long,
        override val rotationDegrees: Int,
        override val pixelFormat: CameraPixelFormat,
        override val planes: List<CameraFramePlane>,
        override val cropRegion: CameraFrameCrop?
    ) : CameraFrame {

        override fun close() = Unit
    }

    private class InvalidLut(
        private val delegate: ColorLut3D
    ) : ColorLut3D {

        override val edgeSize: Int
            get() = delegate.edgeSize

        override val values: FloatBuffer
            get() = FloatBuffer.wrap(
                FloatArray(24) { 0.5f }
            )
    }
}
