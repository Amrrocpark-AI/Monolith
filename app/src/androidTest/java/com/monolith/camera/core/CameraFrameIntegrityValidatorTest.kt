package com.monolith.camera.core

import java.nio.ByteBuffer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Tests the unified camera frame integrity validator.
 */
class CameraFrameIntegrityValidatorTest {

    @Test
    fun acceptsValidFrame() {
        val result = CameraFrameIntegrityValidator.validate(
            createFrame()
        )

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun rejectsInvalidFrameMetadata() {
        val result = CameraFrameIntegrityValidator.validate(
            createFrame(width = 0)
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.startsWith("Frame metadata:")
            }
        )
    }

    @Test
    fun rejectsInvalidPlaneLayout() {
        val result = CameraFrameIntegrityValidator.validate(
            createFrame(bufferSize = 8)
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.startsWith("Frame layout:")
            }
        )
    }

    @Test
    fun rejectsWritablePlaneBuffer() {
        val validFrame = createFrame()

        val writableFrame = object : CameraFrame by validFrame {
            override val planes = listOf(
                CameraFramePlane(
                    buffer = ByteBuffer.allocate(16),
                    rowStride = 8,
                    pixelStride = 4
                )
            )
        }

        val result =
            CameraFrameIntegrityValidator.validate(writableFrame)

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("buffer must be read-only")
            }
        )
    }
    @Test
    fun collectsMetadataAndLayoutErrorsTogether() {
        val result = CameraFrameIntegrityValidator.validate(
            createFrame(
                width = 0,
                bufferSize = 8
            )
        )

        assertFalse(result.isValid)

        assertTrue(
            result.errors.any {
                it.startsWith("Frame metadata:")
            }
        )

        assertTrue(
            result.errors.any {
                it.startsWith("Frame layout:")
            }
        )
    }

    private fun createFrame(
        width: Int = 2,
        bufferSize: Int = 16
    ): CameraFrame {
        return TestCameraFrame(
            width = width,
            height = 2,
            timestampNanos = 1L,
            rotationDegrees = 0,
            pixelFormat = CameraPixelFormat.RGBA_8888,
            planes = listOf(
                CameraFramePlane(
                    buffer = ByteBuffer.allocate(bufferSize)
                        .asReadOnlyBuffer(),
                    rowStride = 8,
                    pixelStride = 4
                )
            ),
            cropRegion = null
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
}
