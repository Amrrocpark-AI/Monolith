package com.monolith.camera.core

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Central validation entry point for camera frame integrity.
 *
 * Combines metadata validation with plane memory-layout validation.
 * Does not modify buffers or take ownership of the frame.
 */
object CameraFrameIntegrityValidator {

    fun validate(
        frame: CameraFrame
    ): CameraFrameIntegrityValidationResult {

        val metadataResult =
            CameraFrameValidator.validate(frame)

        val layoutResult =
            CameraFramePlaneLayoutValidator.validate(frame)

        val errors = buildList {
            addAll(
                metadataResult.errors.map {
                    "Frame metadata: $it"
                }
            )

            addAll(
                layoutResult.errors.map {
                    "Frame layout: $it"
                }
            )
        }

        return CameraFrameIntegrityValidationResult(
            isValid = errors.isEmpty(),
            errors = errors
        )
    }
}

/**
 * Combined integrity validation result.
 */
data class CameraFrameIntegrityValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
