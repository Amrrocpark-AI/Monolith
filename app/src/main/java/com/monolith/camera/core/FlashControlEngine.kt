
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent still-photo flash control subsystem.
 *
 * Continuous torch illumination belongs to TorchControlEngine.
 * This engine must never treat TORCH as a still-photo flash mode.
 */
interface FlashControlEngine {

    val state: StateFlow<FlashControlState>

    suspend fun configure(hardware: CameraHardwareProfile)

    suspend fun setFlashMode(mode: FlashMode)

    suspend fun resetFlash()

    suspend fun release()
}

/**
 * Runtime state owned exclusively by still-photo flash control.
 */
sealed interface FlashControlState {

    data object Uninitialized : FlashControlState

    data class Ready(
        val cameraId: String,
        val currentMode: FlashMode,
        val supportedModes: Set<FlashMode>,
        val supportVerified: Boolean
    ) : FlashControlState

    data class Applying(
        val requestedMode: FlashMode
    ) : FlashControlState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : FlashControlState

    data object Released : FlashControlState
}

/**
 * Pure validation for still-photo flash requests.
 */
object FlashControlValidator {

    private val stillPhotoModes = setOf(
        FlashMode.OFF,
        FlashMode.AUTO,
        FlashMode.ON
    )

    fun validate(
        mode: FlashMode,
        hardware: CameraHardwareProfile,
        supportedModes: Set<FlashMode>?
    ): FlashValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (mode == FlashMode.TORCH) {
            errors += "TORCH belongs to the independent torch subsystem."
            return FlashValidationResult(false, errors, warnings)
        }

        if (mode !in stillPhotoModes) {
            errors += "Unknown still-photo flash mode."
            return FlashValidationResult(false, errors, warnings)
        }

        if (mode == FlashMode.OFF) {
            return FlashValidationResult(true, errors, warnings)
        }

        if (!hardware.camera.supports(CameraFeature.FLASH_CONTROL)) {
            errors += "Still-photo flash is not supported."
            return FlashValidationResult(false, errors, warnings)
        }

        when {
            supportedModes == null -> {
                warnings += "Supported flash modes have not been verified."
            }

            mode !in supportedModes -> {
                errors += "Requested flash mode is not supported."
            }
        }

        return FlashValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating a flash request.
 */
data class FlashValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
