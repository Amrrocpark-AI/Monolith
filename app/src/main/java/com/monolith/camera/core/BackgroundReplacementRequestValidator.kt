
package com.monolith.camera.core

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Validates all inputs required for one background replacement request.
 *
 * This validator does not modify buffers, retain references,
 * or take ownership of any supplied resource.
 */
object BackgroundReplacementRequestValidator {

    fun validate(
        frame: CameraFrame,
        mask: PortraitSegmentationMask,
        background: BackgroundReplacementImage
    ): BackgroundReplacementRequestValidationResult {

        val errors = mutableListOf<String>()

        val frameResult =
            CameraFrameIntegrityValidator.validate(frame)

        errors += frameResult.errors.map {
            "Camera frame: $it"
        }

        val maskResult =
            PortraitSegmentationMaskValidator.validate(
                mask = mask,
                expectedFrameTimestampNanos = frame.timestampNanos
            )

        errors += maskResult.errors.map {
            "Portrait mask: $it"
        }

        val backgroundResult =
            BackgroundReplacementImageValidator.validate(background)

        errors += backgroundResult.errors.map {
            "Background image: $it"
        }

        return BackgroundReplacementRequestValidationResult(
            isValid = errors.isEmpty(),
            errors = errors.toList()
        )
    }
}

/**
 * Combined validation result for a background replacement request.
 */
data class BackgroundReplacementRequestValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
