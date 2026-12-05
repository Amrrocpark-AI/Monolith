
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent video frame-rate selection subsystem.
 */
interface VideoFrameRateSelectionEngine {

    val state: StateFlow<VideoFrameRateSelectionState>

    suspend fun configure(hardware: CameraHardwareProfile)

    suspend fun selectFrameRate(frameRate: Int)

    suspend fun release()
}

/**
 * Runtime state owned exclusively by frame-rate selection.
 */
sealed interface VideoFrameRateSelectionState {

    data object Uninitialized : VideoFrameRateSelectionState

    data class Ready(
        val cameraId: String,
        val selectedFrameRate: Int?,
        val supportedFrameRates: Set<Int>,
        val supportVerified: Boolean
    ) : VideoFrameRateSelectionState

    data class Applying(
        val requestedFrameRate: Int
    ) : VideoFrameRateSelectionState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : VideoFrameRateSelectionState

    data object Released : VideoFrameRateSelectionState
}

/**
 * Pure validation for video frame-rate requests.
 */
object VideoFrameRateSelectionValidator {

    fun validate(
        frameRate: Int,
        hardware: CameraHardwareProfile
    ): VideoFrameRateSelectionValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!hardware.camera.supports(CameraFeature.VIDEO_RECORDING)) {
            errors += "Video recording is not supported."

            return VideoFrameRateSelectionValidationResult(
                false,
                errors,
                warnings
            )
        }

        if (frameRate <= 0) {
            errors += "Frame rate must be positive."

            return VideoFrameRateSelectionValidationResult(
                false,
                errors,
                warnings
            )
        }

        val listSupport = hardware.videoFrameRateSupport(frameRate)

        val range = hardware.ranges.videoFrameRate
        val rangeSupport = when {
            range != null -> frameRate in range
            hardware.ranges.videoFrameRateDiscovered -> false
            else -> null
        }

        val support = when {
            listSupport == false || rangeSupport == false -> false
            listSupport == true && rangeSupport != false -> true
            else -> null
        }

        when (support) {
            true -> Unit

            false -> {
                errors += "Requested frame rate is not supported."
            }

            null -> {
                warnings += "Frame rate support has not been fully verified."
            }
        }

        return VideoFrameRateSelectionValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating a frame-rate request.
 */
data class VideoFrameRateSelectionValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
