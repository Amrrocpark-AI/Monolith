
package com.monolith.camera.core

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Validates all inputs required by a LUT filtering operation.
 *
 * This validator performs no image processing and does not
 * take ownership of the supplied frame or LUT.
 */
object LUTFilterRequestValidator {

    fun validate(
        frame: CameraFrame,
        lut: ColorLut3D,
        intensity: Float
    ): LUTFilterRequestValidationResult {

        val errors = mutableListOf<String>()

        val frameResult = CameraFrameValidator.validate(frame)

        val planeLayoutResult =
            CameraFramePlaneLayoutValidator.validate(frame)

        val lutResult = ColorLut3DValidator.validate(lut)

        val intensityResult =
            LUTFilterIntensityValidator.validate(intensity)

        errors += frameResult.errors.map {
            "Frame: $it"
        }

        errors += planeLayoutResult.errors.map {
            "Frame layout: $it"
        }

        errors += lutResult.errors.map {
            "LUT: $it"
        }

        errors += intensityResult.errors.map {
            "Intensity: $it"
        }

        return LUTFilterRequestValidationResult(
            isValid = errors.isEmpty(),
            errors = errors
        )
    }
}

/**
 * Combined validation result for a LUT filtering request.
 */
data class LUTFilterRequestValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
