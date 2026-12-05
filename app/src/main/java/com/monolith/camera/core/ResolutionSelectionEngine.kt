
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent photo resolution selection subsystem.
 *
 * Video resolution is owned by a separate subsystem.
 */
interface ResolutionSelectionEngine {

    val state: StateFlow<ResolutionSelectionState>

    suspend fun configure(hardware: CameraHardwareProfile)

    suspend fun selectResolution(resolution: CameraResolution)

    suspend fun resetResolution()

    suspend fun release()
}

/**
 * Runtime state owned exclusively by photo resolution selection.
 */
sealed interface ResolutionSelectionState {

    data object Uninitialized : ResolutionSelectionState

    data class Ready(
        val cameraId: String,
        val currentResolution: CameraResolution?,
        val supportedResolutions: Set<CameraResolution>,
        val supportVerified: Boolean
    ) : ResolutionSelectionState

    data class Applying(
        val requestedResolution: CameraResolution
    ) : ResolutionSelectionState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : ResolutionSelectionState

    data object Released : ResolutionSelectionState
}

/**
 * Pure validation for photo resolution requests.
 */
object ResolutionSelectionValidator {

    fun validate(
        resolution: CameraResolution,
        hardware: CameraHardwareProfile
    ): ResolutionSelectionValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!hardware.camera.supports(CameraFeature.PHOTO_CAPTURE)) {
            errors += "Photo capture is not supported."
            return ResolutionSelectionValidationResult(
                false,
                errors,
                warnings
            )
        }

        when {
            !hardware.photoResolutionsDiscovered -> {
                warnings += "Supported photo resolutions have not been verified."
            }

            resolution !in hardware.supportedPhotoResolutions -> {
                errors += "Requested photo resolution is not supported."
            }
        }

        return ResolutionSelectionValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating a photo resolution request.
 */
data class ResolutionSelectionValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
