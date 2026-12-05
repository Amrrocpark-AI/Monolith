
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent white balance control subsystem.
 *
 * Owns white balance mode selection only.
 * Color grading and other camera controls are separate systems.
 */
interface WhiteBalanceControlEngine {

    val state: StateFlow<WhiteBalanceControlState>

    suspend fun configure(hardware: CameraHardwareProfile)

    suspend fun setWhiteBalance(mode: WhiteBalanceMode)

    suspend fun resetWhiteBalance()

    suspend fun release()
}

/**
 * Runtime state owned exclusively by white balance control.
 */
sealed interface WhiteBalanceControlState {

    data object Uninitialized : WhiteBalanceControlState

    data class Ready(
        val cameraId: String,
        val currentMode: WhiteBalanceMode,
        val supportedModes: Set<WhiteBalanceMode>,
        val supportVerified: Boolean
    ) : WhiteBalanceControlState

    data class Applying(
        val requestedMode: WhiteBalanceMode
    ) : WhiteBalanceControlState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : WhiteBalanceControlState

    data object Released : WhiteBalanceControlState
}

/**
 * Pure validation for white balance mode requests.
 */
object WhiteBalanceControlValidator {

    fun validate(
        mode: WhiteBalanceMode,
        hardware: CameraHardwareProfile,
        supportedModes: Set<WhiteBalanceMode>?
    ): WhiteBalanceValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!hardware.camera.supports(CameraFeature.WHITE_BALANCE)) {
            errors += "White balance control is not supported."
            return WhiteBalanceValidationResult(
                false,
                errors,
                warnings
            )
        }

        when {
            supportedModes == null -> {
                warnings += "Supported white balance modes have not been verified."
            }

            mode !in supportedModes -> {
                errors += "Requested white balance mode is not supported."
            }
        }

        return WhiteBalanceValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating a white balance request.
 */
data class WhiteBalanceValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
