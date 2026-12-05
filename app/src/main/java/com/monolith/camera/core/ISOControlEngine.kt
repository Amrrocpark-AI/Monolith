
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent ISO sensitivity subsystem.
 *
 * Owns manual ISO configuration only.
 * Shutter speed and exposure compensation are separate subsystems.
 */
interface ISOControlEngine {

    val state: StateFlow<ISOControlState>

    suspend fun configure(hardware: CameraHardwareProfile)

    suspend fun setIso(value: Int)

    suspend fun resetIso()

    suspend fun release()
}

/**
 * Runtime state owned exclusively by ISO control.
 */
sealed interface ISOControlState {

    data object Uninitialized : ISOControlState

    data class Ready(
        val cameraId: String,
        val currentIso: Int?,
        val minimumIso: Int,
        val maximumIso: Int,
        val rangeVerified: Boolean
    ) : ISOControlState

    data class Applying(
        val requestedIso: Int?
    ) : ISOControlState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : ISOControlState

    data object Released : ISOControlState
}

/**
 * Pure validation for manual ISO requests.
 */
object ISOControlValidator {

    fun validate(
        value: Int,
        hardware: CameraHardwareProfile
    ): ISOValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (value <= 0) {
            errors += "ISO must be a positive value."
            return ISOValidationResult(false, errors, warnings)
        }

        if (!hardware.camera.supports(CameraFeature.ISO_CONTROL)) {
            errors += "Manual ISO control is not supported."
            return ISOValidationResult(false, errors, warnings)
        }

        val range = hardware.ranges.iso

        when {
            range != null && value !in range -> {
                errors += "ISO is outside the supported hardware range."
            }

            range == null && hardware.ranges.isoDiscovered -> {
                errors += "No usable ISO range was reported."
            }

            range == null -> {
                warnings += "ISO range has not been verified."
            }
        }

        return ISOValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating an ISO request.
 */
data class ISOValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
