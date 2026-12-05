
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent video resolution selection subsystem.
 *
 * Photo resolution is owned by ResolutionSelectionEngine.
 */
interface VideoResolutionSelectionEngine {

    val state: StateFlow<VideoResolutionSelectionState>

    suspend fun configure(hardware: CameraHardwareProfile)

    suspend fun selectResolution(resolution: CameraResolution)

    suspend fun resetResolution()

    suspend fun release()
}

/**
 * Runtime state owned exclusively by video resolution selection.
 */
sealed interface VideoResolutionSelectionState {

    data object Uninitialized : VideoResolutionSelectionState

    data class Ready(
        val cameraId: String,
        val currentResolution: CameraResolution?,
        val supportedResolutions: Set<CameraResolution>,
        val supportVerified: Boolean
    ) : VideoResolutionSelectionState

    data class Applying(
        val requestedResolution: CameraResolution
    ) : VideoResolutionSelectionState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : VideoResolutionSelectionState

    data object Released : VideoResolutionSelectionState
}

/**
 * Pure validation for video resolution requests.
 */
object VideoResolutionSelectionValidator {

    fun validate(
        resolution: CameraResolution,
        hardware: CameraHardwareProfile
    ): VideoResolutionSelectionValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!hardware.camera.supports(CameraFeature.VIDEO_RECORDING)) {
            errors += "Video recording is not supported."
            return VideoResolutionSelectionValidationResult(
                false,
                errors,
                warnings
            )
        }

        when {
            !hardware.videoResolutionsDiscovered -> {
                warnings += "Supported video resolutions have not been verified."
            }

            resolution !in hardware.supportedVideoResolutions -> {
                errors += "Requested video resolution is not supported."
            }
        }

        return VideoResolutionSelectionValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating a video resolution request.
 */
data class VideoResolutionSelectionValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
