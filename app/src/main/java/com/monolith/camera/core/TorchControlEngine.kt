
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent continuous illumination subsystem.
 *
 * Owns torch activation only.
 * Still-photo flash modes belong to FlashControlEngine.
 */
interface TorchControlEngine {

    val state: StateFlow<TorchControlState>

    suspend fun configure(hardware: CameraHardwareProfile)

    suspend fun setTorchEnabled(enabled: Boolean)

    suspend fun release()
}

/**
 * Runtime state owned exclusively by torch control.
 */
sealed interface TorchControlState {

    data object Uninitialized : TorchControlState

    data class Ready(
        val cameraId: String,
        val enabled: Boolean,
        val supportVerified: Boolean
    ) : TorchControlState

    data object Enabling : TorchControlState

    data object Disabling : TorchControlState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : TorchControlState

    data object Released : TorchControlState
}

/**
 * Pure validation for torch activation requests.
 */
object TorchControlValidator {

    fun validate(
        enabled: Boolean,
        hardware: CameraHardwareProfile
    ): TorchValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!enabled) {
            return TorchValidationResult(true, errors, warnings)
        }

        if (!hardware.camera.supportsFlash ||
            !hardware.camera.supports(CameraFeature.FLASH_CONTROL)
        ) {
            errors += "Continuous illumination is not supported."
        }

        return TorchValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating a torch request.
 */
data class TorchValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
