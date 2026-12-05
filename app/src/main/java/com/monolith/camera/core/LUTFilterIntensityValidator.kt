
package com.monolith.camera.core

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Validates LUT filter intensity before processing.
 *
 * Intensity 0 means bypass the LUT effect.
 * Intensity 1 means apply the full LUT effect.
 * Intermediate values blend between the original and filtered image.
 */
object LUTFilterIntensityValidator {

    fun validate(intensity: Float): LUTFilterIntensityValidationResult {
        val errors = mutableListOf<String>()

        if (!intensity.isFinite()) {
            errors += "LUT intensity must be a finite number."
        } else if (intensity !in 0f..1f) {
            errors += "LUT intensity must be between 0 and 1."
        }

        return LUTFilterIntensityValidationResult(
            isValid = errors.isEmpty(),
            errors = errors
        )
    }
}

/**
 * Result of LUT intensity validation.
 */
data class LUTFilterIntensityValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
