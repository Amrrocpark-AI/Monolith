
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent exposure compensation subsystem.
 *
 * Controls exposure compensation in camera-defined steps.
 * ISO and shutter speed belong to separate subsystems.
 */
interface ExposureControlEngine {

    val state: StateFlow<ExposureControlState>

    suspend fun configure(hardware: CameraHardwareProfile)

    suspend fun setExposureCompensation(value: Int)

    suspend fun resetExposure()

    suspend fun release()
}

/**
 * Runtime state owned exclusively by exposure compensation.
 */
sealed interface ExposureControlState {

    data object Uninitialized : ExposureControlState

    data class Ready(
        val cameraId: String,
        val currentValue: Int,
        val minimumValue: Int,
        val maximumValue: Int,
        val rangeVerified: Boolean
    ) : ExposureControlState

    data class Applying(
        val requestedValue: Int
    ) : ExposureControlState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : ExposureControlState

    data object Released : ExposureControlState
}

/**
 * Pure exposure compensation validation.
 */
object ExposureControlValidator {

    fun validate(
        value: Int,
        hardware: CameraHardwareProfile
    ): ExposureValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (value == 0) {
            return ExposureValidationResult(true, errors, warnings)
        }

        if (!hardware.camera.supports(CameraFeature.EXPOSURE_CONTROL)) {
            errors += "Exposure compensation is not supported."
            return ExposureValidationResult(false, errors, warnings)
        }

        val range = hardware.ranges.exposureCompensation

        when {
            range != null && value !in range -> {
                errors += "Exposure compensation is outside the supported range."
            }

            range == null &&
                hardware.ranges.exposureCompensationDiscovered -> {
                errors += "No usable exposure compensation range was reported."
            }

            range == null -> {
                warnings += "Exposure compensation range has not been verified."
            }
        }

        return ExposureValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating an exposure compensation request.
 */
data class ExposureValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
