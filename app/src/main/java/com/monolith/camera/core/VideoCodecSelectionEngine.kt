
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent video codec selection subsystem.
 */
interface VideoCodecSelectionEngine {

    val state: StateFlow<VideoCodecSelectionState>

    suspend fun configure(hardware: CameraHardwareProfile)

    suspend fun selectCodec(codec: VideoCodec)

    suspend fun release()
}

/**
 * Runtime state owned exclusively by video codec selection.
 */
sealed interface VideoCodecSelectionState {

    data object Uninitialized : VideoCodecSelectionState

    data class Ready(
        val cameraId: String,
        val selectedCodec: VideoCodec?,
        val supportedCodecs: Set<VideoCodec>,
        val supportVerified: Boolean
    ) : VideoCodecSelectionState

    data class Applying(
        val requestedCodec: VideoCodec
    ) : VideoCodecSelectionState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : VideoCodecSelectionState

    data object Released : VideoCodecSelectionState
}

/**
 * Pure validation for video codec requests.
 */
object VideoCodecSelectionValidator {

    fun validate(
        codec: VideoCodec,
        hardware: CameraHardwareProfile
    ): VideoCodecSelectionValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!hardware.camera.supports(CameraFeature.VIDEO_RECORDING)) {
            errors += "Video recording is not supported."

            return VideoCodecSelectionValidationResult(
                false,
                errors,
                warnings
            )
        }

        when (hardware.videoCodecSupport(codec)) {
            true -> Unit

            false -> {
                errors += "Requested video codec is not supported."
            }

            null -> {
                warnings += "Video codec support has not been verified."
            }
        }

        return VideoCodecSelectionValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating a video codec request.
 */
data class VideoCodecSelectionValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
