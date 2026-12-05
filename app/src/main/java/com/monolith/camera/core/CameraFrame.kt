
package com.monolith.camera.core

import java.nio.ByteBuffer

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Shared, platform-independent camera frame contract.
 *
 * A frame is valid only until close() is called.
 * Consumers must not retain plane buffers after closing the frame.
 *
 * Frame ownership must be explicit across asynchronous pipelines.
 */
interface CameraFrame : AutoCloseable {

    val width: Int

    val height: Int

    val timestampNanos: Long

    val rotationDegrees: Int

    val pixelFormat: CameraPixelFormat

    val planes: List<CameraFramePlane>

    val cropRegion: CameraFrameCrop?

    override fun close()
}

/**
 * Describes one read-only image plane.
 *
 * The buffer must be exposed as a read-only view.
 * Its current position marks the beginning of the
 * accessible image data, and its limit marks the end.
 *
 * rowStride and pixelStride describe the memory layout.
 * Consumers must use remaining() rather than capacity()
 * when validating accessible image data.
 *
 * The buffer position and limit must remain stable
 * while the frame is being consumed.
 */
data class CameraFramePlane(
    val buffer: ByteBuffer,
    val rowStride: Int,
    val pixelStride: Int
)

/**
 * Supported frame pixel formats.
 *
 * Actual availability must be discovered at runtime.
 */
enum class CameraPixelFormat {
    YUV_420_888,
    RGBA_8888,
    RGB_888,
    UNKNOWN
}

/**
 * Optional crop region expressed in frame coordinates.
 *
 * Right and bottom are exclusive boundaries.
 */
data class CameraFrameCrop(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {

    fun isValidFor(
        frameWidth: Int,
        frameHeight: Int
    ): Boolean {
        return frameWidth > 0 &&
            frameHeight > 0 &&
            left >= 0 &&
            top >= 0 &&
            right > left &&
            bottom > top &&
            right <= frameWidth &&
            bottom <= frameHeight
    }
}

/**
 * Pure structural validation for frame metadata.
 */
object CameraFrameValidator {

    fun validate(frame: CameraFrame): CameraFrameValidationResult {

        val errors = mutableListOf<String>()

        if (frame.width <= 0 || frame.height <= 0) {
            errors += "Frame dimensions must be positive."
        }

        if (frame.timestampNanos < 0L) {
            errors += "Frame timestamp cannot be negative."
        }

        if (frame.rotationDegrees !in setOf(0, 90, 180, 270)) {
            errors += "Frame rotation must be 0, 90, 180, or 270."
        }

        if (frame.pixelFormat == CameraPixelFormat.UNKNOWN) {
            errors += "Frame pixel format is unknown."
        }

        if (frame.planes.isEmpty()) {
            errors += "Frame must contain at least one image plane."
        }

        frame.planes.forEachIndexed { index, plane ->
            if (plane.rowStride <= 0) {
                errors += "Plane $index has an invalid row stride."
            }

            if (plane.pixelStride <= 0) {
                errors += "Plane $index has an invalid pixel stride."
            }

            if (!plane.buffer.isReadOnly) {
                errors += "Plane $index buffer must be read-only."
            }
        }

        frame.cropRegion?.let { crop ->
            if (!crop.isValidFor(frame.width, frame.height)) {
                errors += "Frame crop region is outside frame boundaries."
            }
        }

        return CameraFrameValidationResult(
            isValid = errors.isEmpty(),
            errors = errors
        )
    }
}

/**
 * Result of validating frame structure.
 */
data class CameraFrameValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
