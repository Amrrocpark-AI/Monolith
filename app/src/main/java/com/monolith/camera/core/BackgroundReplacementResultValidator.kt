
package com.monolith.camera.core

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Validates the output of one background replacement operation.
 *
 * This validator does not modify or close the output.
 * Ownership remains with the caller.
 */
object BackgroundReplacementResultValidator {

    fun validate(
        result: BackgroundReplacementResult,
        expectedFrameTimestampNanos: Long
    ): BackgroundReplacementResultValidationResult {

        val errors = mutableListOf<String>()

        if (expectedFrameTimestampNanos < 0L) {
            errors += "Expected frame timestamp cannot be negative."
        }

        if (result.frameTimestampNanos != expectedFrameTimestampNanos) {
            errors += "Replacement result timestamp does not match the source frame."
        }

        val outputResult =
            RgbaFrameOutputValidator.validate(result.output)

        errors += outputResult.errors.map {
            "Replacement output: $it"
        }

        return BackgroundReplacementResultValidationResult(
            isValid = errors.isEmpty(),
            errors = errors.toList()
        )
    }
}

/**
 * Validation result for a background replacement output.
 */
data class BackgroundReplacementResultValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
