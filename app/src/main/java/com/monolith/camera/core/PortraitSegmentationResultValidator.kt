package com.monolith.camera.core

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Validates a portrait segmentation result against its source frame.
 *
 * This validator does not modify, close, or take ownership
 * of the result or its segmentation mask.
 */
object PortraitSegmentationResultValidator {

    fun validate(
        result: PortraitSegmentationResult,
        expectedFrameTimestampNanos: Long
    ): PortraitSegmentationResultValidationResult {

        val errors = mutableListOf<String>()

        if (expectedFrameTimestampNanos < 0L) {
            errors += "Expected frame timestamp cannot be negative."
        }

        if (result.frameTimestampNanos != expectedFrameTimestampNanos) {
            errors += "Segmentation result timestamp does not match the camera frame."
        }

        if (
            result.status == PortraitSegmentationStatus.SUBJECT_FOUND &&
            result.mask == null
        ) {
            errors += "A subject-found result must contain a mask."
        }

        if (
            result.status == PortraitSegmentationStatus.NO_SUBJECT &&
            result.mask != null
        ) {
            errors += "A no-subject result must not contain a mask."
        }

        result.mask?.let { mask ->
            val maskResult = PortraitSegmentationMaskValidator.validate(
                mask = mask,
                expectedFrameTimestampNanos = expectedFrameTimestampNanos
            )

            errors += maskResult.errors.map {
                "Segmentation mask: $it"
            }
        }

        return PortraitSegmentationResultValidationResult(
            isValid = errors.isEmpty(),
            errors = errors.toList()
        )
    }
}

/**
 * Validation result for one portrait segmentation operation.
 */
data class PortraitSegmentationResultValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
