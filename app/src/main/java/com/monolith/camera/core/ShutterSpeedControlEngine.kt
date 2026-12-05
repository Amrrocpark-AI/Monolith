
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent shutter speed control subsystem.
 *
 * Owns manual exposure time only.
 * ISO and exposure compensation are separate subsystems.
 */
interface ShutterSpeedControlEngine {

    val state: StateFlow<ShutterSpeedControlState>

    suspend fun configure(hardware: CameraHardwareProfile)

    suspend fun setExposureTime(valueNs: Long)

    suspend fun resetShutterSpeed()

    suspend fun release()
}

/**
 * Runtime state owned exclusively by shutter speed control.
 */
sealed interface ShutterSpeedControlState {

    data object Uninitialized : ShutterSpeedControlState

    data class Ready(
        val cameraId: String,
        val currentExposureTimeNs: Long?,
        val minimumExposureTimeNs: Long,
        val maximumExposureTimeNs: Long,
        val rangeVerified: Boolean
    ) : ShutterSpeedControlState

    data class Applying(
        val requestedExposureTimeNs: Long?
    ) : ShutterSpeedControlState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : ShutterSpeedControlState

    data object Released : ShutterSpeedControlState
}

/**
 * Pure validation for manual shutter speed requests.
 */
object ShutterSpeedControlValidator {

    fun validate(
        valueNs: Long,
        hardware: CameraHardwareProfile
    ): ShutterSpeedValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (valueNs <= 0L) {
            errors += "Exposure time must be positive."
            return ShutterSpeedValidationResult(
                false,
                errors,
                warnings
            )
        }

        if (!hardware.camera.supports(CameraFeature.SHUTTER_SPEED)) {
            errors += "Manual shutter speed control is not supported."
            return ShutterSpeedValidationResult(
                false,
                errors,
                warnings
            )
        }

        val range = hardware.ranges.exposureTimeNs

        when {
            range != null && valueNs !in range -> {
                errors += "Exposure time is outside the supported hardware range."
            }

            range == null && hardware.ranges.exposureTimeDiscovered -> {
                errors += "No usable exposure time range was reported."
            }

            range == null -> {
                warnings += "Exposure time range has not been verified."
            }
        }

        return ShutterSpeedValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating a shutter speed request.
 */
data class ShutterSpeedValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
